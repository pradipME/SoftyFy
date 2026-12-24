#!/usr/bin/env python3
"""
YouTube Music Backend for SoftyFy
Provides search and streaming via ytmusicapi + yt-dlp
"""
import json
import os
import logging
import re
import secrets
import shutil
import subprocess
import sys
import threading
import time
from concurrent.futures import ThreadPoolExecutor
from difflib import SequenceMatcher
from flask import Flask, request, jsonify
from flask_cors import CORS
from ytmusicapi import YTMusic
import yt_dlp

# Configure logging
logging.basicConfig(level=logging.INFO)
logger = logging.getLogger(__name__)

app = Flask(__name__)

# Configure CORS with specific headers for ngrok
CORS(app, resources={r"/*": {"origins": "*"}},
     allow_headers=["Content-Type", "ngrok-skip-browser-warning"],
     expose_headers=["Content-Length", "Content-Range", "Accept-Ranges"])

# Initialize YTMusic
ytmusic = YTMusic()

# Short-lived in-memory cache for search responses. The backend runs on one
# Termux process behind a Cloudflare tunnel, so avoiding a repeated mobile ->
# YouTube -> tunnel round-trip is the cheapest speed win available.
SEARCH_CACHE = {}
SEARCH_CACHE_LOCK = threading.RLock()
SEARCH_CACHE_TTL_SECONDS = 5 * 60
SEARCH_CACHE_MAX_ENTRIES = 128


def _search_cache_key(kind: str, query: str, limit: int) -> str:
    normalized = ''.join(char for char in str(query).casefold() if char.isalnum())
    return f"{kind}:{limit}:{normalized}"


def _search_cache_get(key: str):
    now = time.time()
    with SEARCH_CACHE_LOCK:
        entry = SEARCH_CACHE.get(key)
        if entry is None:
            return None
        expires_at, payload = entry
        if expires_at <= now:
            SEARCH_CACHE.pop(key, None)
            return None
        return payload


def _search_cache_set(key: str, payload: dict) -> None:
    with SEARCH_CACHE_LOCK:
        if len(SEARCH_CACHE) >= SEARCH_CACHE_MAX_ENTRIES:
            oldest_key = min(SEARCH_CACHE, key=lambda item: SEARCH_CACHE[item][0])
            SEARCH_CACHE.pop(oldest_key, None)
        SEARCH_CACHE[key] = (time.time() + SEARCH_CACHE_TTL_SECONDS, payload)


def _cached_json(payload: dict):
    """JSON response with edge-cache hints for Cloudflare.

    Cloudflare still needs a Cache Rule for these API paths; these headers make
    repeated queries cacheable at the edge instead of travelling to the mobile.
    """
    response = jsonify(payload)
    response.headers['Cache-Control'] = 'public, max-age=60, s-maxage=300, stale-while-revalidate=600'
    return response

# Small, short-lived listening rooms. The backend is run as one Flask process,
# so keeping this state in memory is enough for the two-person MVP.
ROOMS = {}
ROOMS_LOCK = threading.RLock()
ROOM_TTL_SECONDS = 6 * 60 * 60
ROOM_CAPACITY = 2


def _clean_room_code(value):
    code = str(value or '').strip()
    return code if re.fullmatch(r'\d{5}', code) else None


def _clean_member_id(value):
    member_id = str(value or '').strip()
    return member_id if re.fullmatch(r'[A-Za-z0-9_-]{8,80}', member_id) else None


def _prune_rooms(now=None):
    now = now or time.time()
    for code, room in list(ROOMS.items()):
        if now - room['lastActivity'] > ROOM_TTL_SECONDS:
            ROOMS.pop(code, None)


def _public_room(room):
    return {
        'code': room['code'],
        'hostId': room['hostId'],
        'members': list(room['members']),
        'capacity': ROOM_CAPACITY,
        'playback': room['playback'],
        'serverTime': int(time.time() * 1000),
    }


def _room_song(value):
    if not isinstance(value, dict):
        return None
    song_id = str(value.get('id') or '').strip()[:180]
    title = str(value.get('title') or '').strip()[:300]
    artist = str(value.get('artist') or '').strip()[:300]
    if not song_id or not title or not artist:
        return None

    video_id = str(value.get('videoId') or '').strip()
    if not re.fullmatch(r'[A-Za-z0-9_-]{6,20}', video_id):
        video_id = None

    # Never share expiring direct stream URLs between devices. YouTube tracks
    # are resolved independently by each listener; local app assets are safe.
    audio_src = str(value.get('audioSrc') or '').strip()
    if not audio_src.startswith('/') or audio_src.startswith('//'):
        audio_src = ''
    cover_src = str(value.get('coverSrc') or '').strip()[:1200]
    if not (cover_src.startswith('/') or cover_src.startswith('https://') or cover_src.startswith('http://')):
        cover_src = ''

    duration = value.get('durationSec', 0)
    try:
        duration = max(0, min(float(duration), 24 * 60 * 60))
    except (TypeError, ValueError):
        duration = 0

    return {
        'id': song_id,
        'title': title,
        'artist': artist,
        'album': str(value.get('album') or '')[:300],
        'durationSec': duration,
        'audioSrc': audio_src,
        'coverSrc': cover_src,
        'library': str(value.get('library') or 'Music')[:120],
        'videoId': video_id,
        'source': 'youtube' if video_id or value.get('source') == 'youtube' else 'local',
    }


@app.route('/rooms', methods=['POST'])
def create_listening_room():
    payload = request.get_json(silent=True) or {}
    member_id = _clean_member_id(payload.get('memberId'))
    if not member_id:
        return jsonify({'error': 'A valid memberId is required'}), 400

    now = time.time()
    with ROOMS_LOCK:
        _prune_rooms(now)
        for _ in range(100):
            code = str(secrets.randbelow(90000) + 10000)
            if code not in ROOMS:
                break
        else:
            return jsonify({'error': 'Could not create a room. Try again.'}), 503

        room = {
            'code': code,
            'hostId': member_id,
            'members': [member_id],
            'playback': None,
            'lastActivity': now,
        }
        ROOMS[code] = room
        return jsonify({'room': _public_room(room)}), 201


@app.route('/rooms/<code>/join', methods=['POST'])
def join_listening_room(code):
    code = _clean_room_code(code)
    payload = request.get_json(silent=True) or {}
    member_id = _clean_member_id(payload.get('memberId'))
    if not code or not member_id:
        return jsonify({'error': 'Enter a valid five-digit room code'}), 400

    now = time.time()
    with ROOMS_LOCK:
        _prune_rooms(now)
        room = ROOMS.get(code)
        if room is None:
            return jsonify({'error': 'Room not found. Check the code and try again.'}), 404
        if member_id not in room['members'] and len(room['members']) >= ROOM_CAPACITY:
            return jsonify({'error': 'This room already has two listeners.'}), 409
        if member_id not in room['members']:
            room['members'].append(member_id)
        room['lastActivity'] = now
        return jsonify({'room': _public_room(room)})


@app.route('/rooms/<code>', methods=['GET', 'DELETE'])
def listening_room(code):
    code = _clean_room_code(code)
    member_id = _clean_member_id(request.args.get('memberId'))
    if not code or not member_id:
        return jsonify({'error': 'A valid room code and memberId are required'}), 400

    now = time.time()
    with ROOMS_LOCK:
        _prune_rooms(now)
        room = ROOMS.get(code)
        if room is None:
            return jsonify({'error': 'Room not found. It may have expired.'}), 404
        if member_id not in room['members']:
            return jsonify({'error': 'You are not a member of this room.'}), 403

        room['lastActivity'] = now
        if request.method == 'GET':
            return jsonify({'room': _public_room(room)})

        if member_id == room['hostId']:
            ROOMS.pop(code, None)
        else:
            room['members'] = [value for value in room['members'] if value != member_id]
        return jsonify({'ok': True})


@app.route('/rooms/<code>/playback', methods=['POST'])
def update_listening_room_playback(code):
    code = _clean_room_code(code)
    payload = request.get_json(silent=True) or {}
    member_id = _clean_member_id(payload.get('memberId'))
    snapshot = payload.get('playback') or {}
    if not code or not member_id or not isinstance(snapshot, dict):
        return jsonify({'error': 'A valid room, member, and playback state are required'}), 400

    track = _room_song(snapshot.get('track'))
    if track is None:
        return jsonify({'error': 'Choose a song before syncing playback'}), 400

    raw_queue = snapshot.get('queue')
    queue = []
    if isinstance(raw_queue, list):
        queue = [song for song in (_room_song(value) for value in raw_queue[:100]) if song]
    if not any(song['id'] == track['id'] for song in queue):
        queue.insert(0, track)

    try:
        position = max(0, float(snapshot.get('position') or 0))
    except (TypeError, ValueError):
        position = 0
    if track['durationSec'] > 0:
        position = min(position, track['durationSec'])

    now = time.time()
    with ROOMS_LOCK:
        _prune_rooms(now)
        room = ROOMS.get(code)
        if room is None:
            return jsonify({'error': 'Room not found. It may have expired.'}), 404
        if member_id not in room['members']:
            return jsonify({'error': 'You are not a member of this room.'}), 403

        previous_version = room['playback']['version'] if room['playback'] else 0
        room['playback'] = {
            'track': track,
            'queue': queue,
            'position': position,
            'playing': snapshot.get('playing') is True,
            'updatedAt': int(now * 1000),
            'version': previous_version + 1,
            # The request member is authoritative. Each device uses this to
            # avoid re-applying (and re-publishing) its own playback change.
            'actorId': member_id,
        }
        room['lastActivity'] = now
        return jsonify({'room': _public_room(room)})

# yt-dlp configuration for audio extraction
YDL_OPTS = {
    'format': 'bestaudio/best',
    'extractaudio': True,
    'audioformat': 'm4a',
    'noplaylist': True,
    'quiet': True,
    'no_warnings': True,
    'ignoreerrors': True,
    'source_address': '0.0.0.0',
    'socket_timeout': 20,
}


def _audio_stream_variants(formats):
    """Return the best and a lower-bitrate audio-only format when available."""
    audio_formats = [
        item for item in (formats or [])
        if item.get('acodec') != 'none' and item.get('vcodec') == 'none' and item.get('url')
    ]
    if not audio_formats:
        audio_formats = [
            item for item in (formats or [])
            if item.get('acodec') != 'none' and item.get('url')
        ]
    if not audio_formats:
        return None, None

    def bitrate(item):
        try:
            return float(item.get('abr') or item.get('tbr') or 0)
        except (TypeError, ValueError):
            return 0.0

    best = max(audio_formats, key=bitrate)
    lower_options = [item for item in audio_formats if 0 < bitrate(item) <= 96]
    if lower_options:
        low = max(lower_options, key=bitrate)
    else:
        low = min(audio_formats, key=bitrate)
    return best, low


# Stream URLs are signed and expire after a few hours. Cache extracted info for
# 45 minutes so repeated play/prefetch requests do not hit YouTube every time.
STREAM_CACHE = {}
STREAM_CACHE_LOCK = threading.RLock()
STREAM_CACHE_TTL_SECONDS = 45 * 60
MIN_YTDLP_VERSION = (2026, 8, 19)
_last_ytdlp_upgrade = 0.0
_ytdlp_upgrade_lock = threading.Lock()
_last_stream_error = None
_last_stream_status = None
_last_stream_ms = None
STREAM_EXTRACTION_DEADLINE_SECONDS = 55
_extract_lock = threading.Lock()


def _version_tuple(text):
    parts = []
    for token in str(text or '').split('.'):
        match = re.match(r'\d+', token)
        if not match:
            break
        parts.append(int(match.group()))
    while len(parts) < 3:
        parts.append(0)
    return tuple(parts[:3])


def _ytdlp_version():
    try:
        import yt_dlp.version
        return str(yt_dlp.version.__version__)
    except Exception:
        return 'unknown'


def _upgrade_ytdlp(force=False):
    """Best-effort self-heal for an outdated yt-dlp on the Termux backend."""
    global _last_ytdlp_upgrade
    now = time.time()
    if not force and now - _last_ytdlp_upgrade < 10 * 60:
        return False
    with _ytdlp_upgrade_lock:
        if not force and time.time() - _last_ytdlp_upgrade < 10 * 60:
            return False
        _last_ytdlp_upgrade = time.time()
        try:
            result = subprocess.run(
                [sys.executable, '-m', 'pip', 'install', '--disable-pip-version-check', '-U', 'yt-dlp'],
                capture_output=True, text=True, timeout=120,
            )
            logger.info('yt-dlp upgrade rc=%s: %s', result.returncode,
                        (result.stdout or result.stderr).strip()[-400:])
            return result.returncode == 0
        except Exception as e:
            logger.warning('yt-dlp upgrade failed: %s', e)
            return False


def _stream_cache_get(video_id):
    now = time.time()
    with STREAM_CACHE_LOCK:
        entry = STREAM_CACHE.get(video_id)
        if entry is None:
            return None
        expires_at, payload = entry
        if expires_at <= now:
            STREAM_CACHE.pop(video_id, None)
            return None
        return payload


def _stream_cache_set(video_id, payload):
    with STREAM_CACHE_LOCK:
        if len(STREAM_CACHE) >= 64:
            oldest = min(STREAM_CACHE, key=lambda key: STREAM_CACHE[key][0])
            STREAM_CACHE.pop(oldest, None)
        STREAM_CACHE[video_id] = (time.time() + STREAM_CACHE_TTL_SECONDS, payload)


def _subprocess_extract(video_id, extra_args=(), timeout=18):
    """Run yt-dlp in a fresh, hard-timeout process (safe on slow mobile CPUs)."""
    js_args = ['--js-runtimes', 'deno'] if shutil.which('deno') else []
    cmd = [
        sys.executable, '-m', 'yt_dlp',
        '--dump-single-json', '--no-playlist', '--no-warnings',
        '--socket-timeout', '10',
        *js_args,
        *extra_args,
        f'https://www.youtube.com/watch?v={video_id}',
    ]
    try:
        proc = subprocess.run(cmd, capture_output=True, text=True, timeout=timeout)
    except subprocess.TimeoutExpired as e:
        raise RuntimeError('yt-dlp timed out') from e
    if proc.returncode != 0 or not proc.stdout.strip():
        lines = [line.strip() for line in (proc.stderr or '').splitlines() if line.strip()]
        detail = next((line for line in lines if 'ERROR:' in line), lines[-1] if lines else '')
        raise RuntimeError(detail[:400] or f'yt-dlp exited with {proc.returncode}')
    try:
        return json.loads(proc.stdout)
    except ValueError as e:
        raise RuntimeError('yt-dlp returned invalid JSON') from e


def _extract_stream_info(video_id):
    """Extract audio formats with hard per-attempt timeouts and real diagnostics."""
    global _last_stream_error, _last_stream_status, _last_stream_ms
    started = time.monotonic()

    def elapsed():
        return time.monotonic() - started

    cached = _stream_cache_get(video_id)
    if cached is not None:
        _last_stream_status = 'cache'
        _last_stream_ms = 0
        _last_stream_error = None
        return cached

    if not _extract_lock.acquire(blocking=False):
        _last_stream_status = 'busy'
        _last_stream_error = 'Stream extraction already in progress'
        raise RuntimeError('Stream extraction already in progress')

    try:
        version = _ytdlp_version()
        if version == 'unknown' or _version_tuple(version) < MIN_YTDLP_VERSION:
            logger.warning('yt-dlp %s is outdated; upgrading before stream extraction', version)
            _upgrade_ytdlp(force=True)

        # Different YouTube player clients behave differently under mobile-IP bot
        # checks; try a short list rather than giving up on the first failure.
        client_variants = [
            (),
            ('--extractor-args', 'youtube:player_client=tv_embedded'),
            ('--extractor-args', 'youtube:player_client=android_vr'),
            ('--extractor-args', 'youtube:player_client=web_safari'),
        ]
        errors = []
        for extra_args in client_variants:
            remaining = STREAM_EXTRACTION_DEADLINE_SECONDS - elapsed()
            if remaining < 5:
                errors.append('extraction deadline reached')
                break
            try:
                info = _subprocess_extract(video_id, extra_args, timeout=min(18, remaining))
                if info and info.get('formats'):
                    _stream_cache_set(video_id, info)
                    _last_stream_status = 'ok'
                    _last_stream_ms = int(elapsed() * 1000)
                    _last_stream_error = None
                    return info
                errors.append('no formats in yt-dlp output')
            except Exception as e:
                errors.append(str(e)[:400])

        message = '; '.join(dict.fromkeys(errors)) or 'yt-dlp extraction failed'
        if 'not a bot' in message and not shutil.which('deno'):
            message += ' (hint: install deno on Termux for JS challenge solving)'
        _last_stream_error = message[:500]
        _last_stream_status = 'error'
        _last_stream_ms = int(elapsed() * 1000)
        raise RuntimeError(message)
    finally:
        _extract_lock.release()


@app.route('/health')
def health_check():
    """Health check endpoint"""
    return jsonify({
        "status": "ok",
        "service": "SoftyFy YouTube Music Backend",
        "version": "autoupdate-test-1",
        "yt_dlp_version": _ytdlp_version(),
        "last_stream_status": _last_stream_status,
        "last_stream_ms": _last_stream_ms,
        "last_stream_error": _last_stream_error,
    })

@app.route('/search')
def search():
    """
    Search YouTube Music for songs
    Query params: q (query string), limit (optional, default 20)
    Returns: list of songs with videoId, title, artist, thumbnails, duration
    """
    query = request.args.get('q', '').strip()
    limit = request.args.get('limit', 20, type=int)

    if not query:
        return jsonify({"error": "Query parameter 'q' is required"}), 400

    cache_key = _search_cache_key('search', query, limit)
    cached = _search_cache_get(cache_key)
    if cached is not None:
        return _cached_json(cached)

    try:
        logger.info(f"Searching for: {query}")
        results = ytmusic.search(query, filter='songs', limit=limit)

        songs = []
        for item in results:
            if item.get('resultType') != 'song':
                continue

            video_id = item.get('videoId')
            if not video_id:
                continue

            formatted = format_song_item(item, video_id)
            if formatted:
                songs.append(formatted)

        logger.info(f"Found {len(songs)} songs for query: {query}")
        payload = {"songs": songs}
        _search_cache_set(cache_key, payload)
        return _cached_json(payload)

    except Exception as e:
        logger.error(f"Search error: {e}")
        return jsonify({"error": str(e)}), 500

@app.route('/get-stream')
def get_stream():
    """
    Get direct audio stream URL for a YouTube video
    Query params: id (video ID)
    Returns: direct playable audio URL
    """
    video_id = request.args.get('id', '').strip()

    if not video_id:
        return jsonify({"error": "Video ID parameter 'id' is required"}), 400
    if not re.fullmatch(r'[A-Za-z0-9_-]{11}', video_id):
        return jsonify({"error": "Invalid video ID"}), 400

    try:
        logger.info(f"Getting stream for video: {video_id}")

        info = _extract_stream_info(video_id)

        # Return two signed variants so each listener can choose based on
        # their own measured connection instead of inheriting the host's.
        best_audio, low_audio = _audio_stream_variants(info.get('formats', []))
        if best_audio is None:
            return jsonify({"error": "No audio format found"}), 404

        stream_url = best_audio.get('url')
        if not stream_url:
            return jsonify({"error": "No stream URL in selected format"}), 404

        logger.info(f"Stream URL retrieved for {video_id}")
        return jsonify({
            "streamUrl": stream_url,
            "streamUrlLQ": (low_audio or best_audio).get('url'),
            "format": best_audio.get('ext', 'm4a'),
            "bitrate": best_audio.get('abr') or best_audio.get('tbr'),
            "bitrateLQ": (low_audio or best_audio).get('abr') or (low_audio or best_audio).get('tbr'),
            "title": info.get('title', ''),
            "duration": info.get('duration', 0),
        })

    except Exception as e:
        logger.error(f"Stream error for {video_id}: {e}")
        return jsonify({"error": str(e)}), 502

@app.route('/song-details')
def song_details():
    """
    Get detailed song information including stream URL
    Query params: id (video ID)
    Returns: complete song object with stream URL
    """
    video_id = request.args.get('id', '').strip()

    if not video_id:
        return jsonify({"error": "Video ID parameter 'id' is required"}), 400

    try:
        # Get song details from YTMusic
        song = ytmusic.get_song(video_id)

        if not song:
            return jsonify({"error": "Song not found"}), 404

        video_details = song.get('videoDetails', {})

        # Get stream URL
        info = _extract_stream_info(video_id)
        formats = info.get('formats', [])
        best_audio, low_audio = _audio_stream_variants(formats)
        stream_url = best_audio.get('url') if best_audio else None
        stream_url_lq = (low_audio or best_audio).get('url') if best_audio else None

        thumbnails = video_details.get('thumbnail', {}).get('thumbnails', [])
        thumb_url = thumbnails[-1]['url'] if thumbnails else f"https://i.ytimg.com/vi/{video_id}/hqdefault.jpg"

        duration_sec = int(video_details.get('lengthSeconds', 0))

        return jsonify({
            "videoId": video_id,
            "title": video_details.get('title', 'Unknown Title'),
            "artist": video_details.get('author', 'Unknown Artist'),
            "album": song.get('album', {}).get('name', '') if song.get('album') else "",
            "durationSec": duration_sec,
            "thumbnail": thumb_url,
            "streamUrl": stream_url,
            "streamUrlLQ": stream_url_lq,
            "viewCount": int(video_details.get('viewCount', 0)),
        })

    except Exception as e:
        logger.error(f"Song details error for {video_id}: {e}")
        return jsonify({"error": str(e)}), 500

def parse_duration(duration_str: str) -> int:
    """Parse duration string (e.g., '3:45' or '1:23:45') to seconds"""
    try:
        parts = duration_str.split(':')
        if len(parts) == 2:
            return int(parts[0]) * 60 + int(parts[1])
        elif len(parts) == 3:
            return int(parts[0]) * 3600 + int(parts[1]) * 60 + int(parts[2])
        return 0
    except:
        return 0


def _thumbnail_items(thumbnails, target_width: int = 320) -> list[dict]:
    """Keep one thumbnail near the rendered size instead of the largest asset.

    Search rows only need a small image; carrying the full-resolution thumbnail
    through every result slows the list down on mobile.
    """
    if not isinstance(thumbnails, list):
        return []
    best = None
    for item in thumbnails:
        if not isinstance(item, dict):
            continue
        url = str(item.get('url') or '').strip()
        if not url:
            continue
        try:
            width = float(item.get('width') or 0)
            height = float(item.get('height') or 0)
        except (TypeError, ValueError):
            width = height = 0
        score = abs(max(width, height) - target_width)
        if best is None or score < best[0]:
            best = (score, {**item, 'url': url})
    return [best[1]] if best else []


def _thumbnail_url(thumbnails, video_id: str = '', target_width: int = 320) -> str:
    fallback = f"https://i.ytimg.com/vi/{video_id}/hqdefault.jpg" if video_id else ''
    items = _thumbnail_items(thumbnails, target_width)
    return items[0]['url'] if items else fallback


def format_song_item(item: dict, video_id: str, artist_fallback: str = '') -> dict | None:
    """Format a song item from various YTMusic responses."""
    if item.get('resultType') and item.get('resultType') != 'song':
        return None

    if not video_id:
        return None

    thumbnails = item.get('thumbnails', [])
    thumb_url = _thumbnail_url(thumbnails, video_id)

    duration_text = str(item.get('duration') or item.get('length') or '0:00')
    duration_sec = item.get('duration_seconds') or item.get('durationSec') or parse_duration(duration_text)

    artists = item.get('artists') or []
    if isinstance(artists, (dict, str)):
        artists = [artists]

    album = item.get('album')
    album_artists = album.get('artists', []) if isinstance(album, dict) else []
    if isinstance(album_artists, (dict, str)):
        album_artists = [album_artists]

    artist_names = []
    for artist in [*artists, *album_artists]:
        name = artist.get('name') if isinstance(artist, dict) else artist if isinstance(artist, str) else None
        if name and name not in artist_names:
            artist_names.append(name)
    if not artist_names:
        artist = item.get('artist') or item.get('author')
        if isinstance(artist, dict):
            artist = artist.get('name')
        artist_name = artist or artist_fallback or 'Unknown Artist'
    else:
        artist_name = ', '.join(artist_names)

    album_name = album.get('name', '') if isinstance(album, dict) else (album or '')

    return {
        "videoId": video_id,
        "title": item.get('title', 'Unknown Title'),
        "artist": artist_name,
        "album": album_name,
        "duration": duration_text,
        "durationSec": duration_sec,
        "thumbnail": thumb_url,
        "viewCount": item.get('viewCount', item.get('views', 0)) or 0,
    }


def _normalized_artist_text(value: str) -> str:
    return ''.join(character for character in str(value).casefold() if character.isalnum())


def _artist_match_score(query: str, name: str) -> float:
    """Score exact, partial, and lightly misspelled artist-name matches."""
    query_words = re.findall(r'[a-z0-9]+', str(query).casefold())
    name_words = re.findall(r'[a-z0-9]+', str(name).casefold())
    normalized_query = ''.join(query_words)
    normalized_name = ''.join(name_words)
    if not normalized_query or not normalized_name:
        return 0.0

    # Keep live one or two character artist suggestions responsive.
    if len(normalized_query) <= 2:
        return 1.0 if normalized_query in normalized_name else 0.0

    if normalized_query in normalized_name:
        extra_words = max(0, len(name_words) - len(query_words))
        return max(0.0, 1.0 - extra_words * 0.12)

    token_scores = []
    for query_word in query_words:
        best = max((
            1.0 if query_word == name_word else
            0.94 if query_word in name_word or name_word in query_word else
            SequenceMatcher(None, query_word, name_word).ratio()
            for name_word in name_words
        ), default=0.0)
        token_scores.append(best)

    if any(score < 0.58 for score in token_scores):
        return 0.0
    extra_words = max(0, len(name_words) - len(query_words))
    return max(0.0, sum(token_scores) / len(token_scores) - extra_words * 0.12)


@app.route('/artist/<browse_id>')
def get_artist(browse_id: str):
    """Get artist details, top tracks, albums, singles, related artists"""
    try:
        logger.info(f"Fetching artist: {browse_id}")
        artist = ytmusic.get_artist(browse_id)
        
        if not artist:
            return jsonify({"error": "Artist not found"}), 404
        
        # Get top songs
        top_songs = []
        if 'songs' in artist and 'results' in artist['songs']:
            for item in artist['songs']['results'][:10]:
                video_id = item.get('videoId')
                if video_id:
                    formatted = format_song_item(item, video_id, artist.get('name', ''))
                    if formatted:
                        top_songs.append(formatted)
        
        # Get albums
        albums = []
        if 'albums' in artist and 'results' in artist['albums']:
            for album in artist['albums']['results'][:20]:
                albums.append({
                    "browseId": album.get('browseId'),
                    "title": album.get('title', 'Unknown Album'),
                    "type": album.get('type', 'Album'),
                    "year": album.get('year', ''),
                    "thumbnails": album.get('thumbnails', []),
                })
        
        # Get singles
        singles = []
        if 'singles' in artist and 'results' in artist['singles']:
            for single in artist['singles']['results'][:20]:
                singles.append({
                    "browseId": single.get('browseId'),
                    "title": single.get('title', 'Unknown Single'),
                    "year": single.get('year', ''),
                    "thumbnails": single.get('thumbnails', []),
                })
        
        # Get related artists
        related = []
        if 'related' in artist and 'results' in artist['related']:
            for rel in artist['related']['results'][:10]:
                linked_artists = rel.get('artists') or []
                primary_artist = linked_artists[0] if linked_artists and isinstance(linked_artists[0], dict) else {}
                related_name = (
                    rel.get('name')
                    or rel.get('artist')
                    or rel.get('title')
                    or primary_artist.get('name')
                )
                if not related_name and rel.get('browseId'):
                    try:
                        related_profile = ytmusic.get_artist(rel['browseId'])
                        related_name = related_profile.get('name') if related_profile else None
                    except Exception as e:
                        logger.debug(f"Could not resolve related artist {rel['browseId']}: {e}")
                if not related_name:
                    continue
                related.append({
                    "browseId": rel.get('browseId'),
                    "name": related_name,
                    "thumbnails": rel.get('thumbnails', []),
                })
        
        # Get artist info
        thumbnails = artist.get('thumbnails', [])
        avatar_url = thumbnails[-1]['url'] if thumbnails else ''
        
        return jsonify({
            "browseId": browse_id,
            "name": artist.get('name', 'Unknown Artist'),
            "description": artist.get('description', ''),
            "subscribers": artist.get('subscribers', ''),
            "avatar": avatar_url,
            "thumbnails": thumbnails,
            "topSongs": top_songs,
            "albums": albums,
            "singles": singles,
            "relatedArtists": related,
        })
        
    except Exception as e:
        logger.error(f"Artist error for {browse_id}: {e}")
        return jsonify({"error": str(e)}), 500


@app.route('/album/<browse_id>')
def get_album(browse_id: str):
    """Get album details with all tracks"""
    try:
        logger.info(f"Fetching album: {browse_id}")
        album = ytmusic.get_album(browse_id)
        
        if not album:
            return jsonify({"error": "Album not found"}), 404
        
        tracks = []
        if 'tracks' in album:
            for item in album['tracks']:
                video_id = item.get('videoId')
                if video_id:
                    formatted = format_song_item(item, video_id)
                    if formatted:
                        tracks.append(formatted)
        
        thumbnails = album.get('thumbnails', [])
        cover_url = thumbnails[-1]['url'] if thumbnails else ''
        
        return jsonify({
            "browseId": browse_id,
            "title": album.get('title', 'Unknown Album'),
            "artists": album.get('artists', []),
            "year": album.get('year', ''),
            "type": album.get('type', 'Album'),
            "trackCount": album.get('trackCount', len(tracks)),
            "duration": album.get('duration', ''),
            "description": album.get('description', ''),
            "thumbnails": thumbnails,
            "coverUrl": cover_url,
            "tracks": tracks,
        })
        
    except Exception as e:
        logger.error(f"Album error for {browse_id}: {e}")
        return jsonify({"error": str(e)}), 500


@app.route('/playlist/<browse_id>')
def get_playlist(browse_id: str):
    """Get playlist details with all tracks"""
    try:
        logger.info(f"Fetching playlist: {browse_id}")
        playlist = ytmusic.get_playlist(browse_id, limit=500)
        
        if not playlist:
            return jsonify({"error": "Playlist not found"}), 404
        
        tracks = []
        if 'tracks' in playlist:
            for item in playlist['tracks']:
                video_id = item.get('videoId')
                if video_id:
                    formatted = format_song_item(item, video_id)
                    if formatted:
                        tracks.append(formatted)
        
        thumbnails = playlist.get('thumbnails', [])
        cover_url = thumbnails[-1]['url'] if thumbnails else ''
        
        return jsonify({
            "browseId": browse_id,
            "title": playlist.get('title', 'Unknown Playlist'),
            "author": playlist.get('author', ''),
            "description": playlist.get('description', ''),
            "trackCount": playlist.get('trackCount', len(tracks)),
            "duration": playlist.get('duration', ''),
            "thumbnails": thumbnails,
            "coverUrl": cover_url,
            "tracks": tracks,
        })
        
    except Exception as e:
        logger.error(f"Playlist error for {browse_id}: {e}")
        return jsonify({"error": str(e)}), 500


@app.route('/charts')
def get_charts():
    """Get charts: Top songs, Top artists, Trending, Viral"""
    try:
        logger.info("Fetching charts")
        charts = ytmusic.get_charts(country='IN') or {}

        def format_chart_items(items: list, item_type: str) -> list:
            formatted = []
            for item in items[:50]:
                if not isinstance(item, dict):
                    continue
                if item_type in ('songs', 'videos'):
                    video_id = item.get('videoId')
                    if video_id:
                        song = format_song_item(item, video_id)
                        if song:
                            formatted.append(song)
                elif item_type == 'artists':
                    browse_id = item.get('browseId')
                    if not browse_id:
                        continue
                    formatted.append({
                        "browseId": item.get('browseId'),
                        "name": item.get('title') or item.get('name', 'Unknown Artist'),
                        "subscribers": item.get('subscribers', ''),
                        "thumbnails": item.get('thumbnails', []) or [],
                    })
            return formatted

        # Newer ytmusicapi chart shapes vary (videos/artists lists, or nested items).
        top_songs = []
        trending = []
        viral = []
        top_artists = []

        if isinstance(charts.get('topSongs'), dict):
            top_songs = format_chart_items(charts.get('topSongs', {}).get('items', []), 'songs')
        if isinstance(charts.get('trending'), dict):
            trending = format_chart_items(charts.get('trending', {}).get('items', []), 'videos')
        if isinstance(charts.get('viral'), dict):
            viral = format_chart_items(charts.get('viral', {}).get('items', []), 'videos')
        if isinstance(charts.get('topArtists'), dict):
            top_artists = format_chart_items(charts.get('topArtists', {}).get('items', []), 'artists')
        elif isinstance(charts.get('artists'), list):
            top_artists = format_chart_items(charts.get('artists', []), 'artists')

        # Fallback: use explore for playable song/video sections when charts lacks them.
        if not (top_songs or trending or viral):
            try:
                explore = ytmusic.get_explore() or {}
                trending_block = explore.get('trending') or {}
                trending_items = trending_block.get('items', []) if isinstance(trending_block, dict) else []
                trending = format_chart_items(trending_items, 'videos')
                top_songs = format_chart_items(explore.get('new_videos', []) or [], 'videos')
                viral = format_chart_items(explore.get('top_episodes', []) or [], 'videos')
                if not top_artists:
                    # no artists in explore; keep empty
                    pass
            except Exception as explore_err:
                logger.warning(f"Charts explore fallback failed: {explore_err}")

        return jsonify({
            "topSongs": top_songs,
            "topArtists": top_artists,
            "trending": trending,
            "viral": viral,
        })

    except Exception as e:
        logger.error(f"Charts error: {e}")
        return jsonify({"error": str(e)}), 500


@app.route('/categories')
def get_categories():
    """Get mood/genre categories and their playlists"""
    try:
        logger.info("Fetching categories")
        mood_categories = ytmusic.get_mood_categories()

        # ytmusicapi returns a dict of sections -> list[{title, params}]
        flat = []
        if isinstance(mood_categories, dict):
            for section, items in mood_categories.items():
                if isinstance(items, list):
                    for item in items:
                        if isinstance(item, dict) and item.get('params'):
                            flat.append(item)
        elif isinstance(mood_categories, list):
            flat = [c for c in mood_categories if isinstance(c, dict) and c.get('params')]

        categories = []
        for cat in flat[:20]:
            cat_id = cat.get('params')
            if not cat_id:
                continue
            try:
                playlists = ytmusic.get_mood_playlists(cat_id)
            except Exception:
                playlists = []
            playlist_items = []
            for pl in (playlists or [])[:10]:
                if not isinstance(pl, dict):
                    continue
                playlist_items.append({
                    "browseId": pl.get('playlistId') or pl.get('browseId'),
                    "title": pl.get('title', 'Unknown Playlist'),
                    "thumbnails": pl.get('thumbnails', []),
                })

            categories.append({
                "params": cat_id,
                "title": cat.get('title', 'Unknown Category'),
                "thumbnails": cat.get('thumbnails', []),
                "playlists": playlist_items,
            })

        return jsonify({"categories": categories})

    except Exception as e:
        logger.error(f"Categories error: {e}")
        return jsonify({"error": str(e)}), 500


@app.route('/new-releases')
def get_new_releases():
    """Get new album/single releases"""
    try:
        logger.info("Fetching new releases")
        # ytmusicapi versions differ: prefer get_new_releases if present, else use explore.
        releases = None
        if hasattr(ytmusic, 'get_new_releases'):
            releases = ytmusic.get_new_releases()
        else:
            explore = ytmusic.get_explore()
            releases = {"albums": {"results": (explore or {}).get('new_releases', [])}}

        items = []
        if isinstance(releases, dict):
            if 'albums' in releases and isinstance(releases['albums'], dict):
                items = releases['albums'].get('results', []) or []
            elif 'new_releases' in releases:
                items = releases.get('new_releases', []) or []
            elif isinstance(releases.get('releases'), list):
                items = releases.get('releases')
        elif isinstance(releases, list):
            items = releases

        albums = []
        for item in items[:30]:
            if not isinstance(item, dict):
                continue
            thumbnails = item.get('thumbnails', []) or []
            albums.append({
                "browseId": item.get('browseId'),
                "title": item.get('title', 'Unknown Album'),
                "artists": item.get('artists', []) or [],
                "year": item.get('year', ''),
                "type": item.get('type', 'Album'),
                "thumbnails": thumbnails,
            })

        return jsonify({"albums": albums})

    except Exception as e:
        logger.error(f"New releases error: {e}")
        return jsonify({"error": str(e)}), 500


@app.route('/radio/<video_id>')
def get_radio(video_id: str):
    """Get radio/watch playlist for a song (infinite mix)"""
    try:
        logger.info(f"Fetching radio for: {video_id}")
        # Build a song radio mix around the selected track. Without radio=True,
        # YouTube Music returns the regular watch queue (often album/order based),
        # which is not a related-song recommendation list.
        watch_playlist = ytmusic.get_watch_playlist(video_id, limit=50, radio=True)
        
        tracks = []
        if 'tracks' in watch_playlist:
            for item in watch_playlist['tracks']:
                vid = item.get('videoId')
                if vid:
                    formatted = format_song_item(item, vid)
                    if formatted:
                        tracks.append(formatted)
        
        logger.info(f"Radio mix ready for {video_id}: {len(tracks)} tracks")
        return jsonify({
            "videoId": video_id,
            "tracks": tracks,
        })
        
    except Exception as e:
        logger.error(f"Radio error for {video_id}: {e}")
        return jsonify({"error": str(e)}), 500


def _artist_candidate_from_item(item: dict, query: str) -> dict | None:
    linked_artists = item.get('artists') or []
    primary_artist = linked_artists[0] if linked_artists and isinstance(linked_artists[0], dict) else {}
    artist_name = item.get('artist') or item.get('name') or item.get('title') or primary_artist.get('name')
    browse_id = item.get('browseId') or item.get('id') or primary_artist.get('id')
    if not artist_name or not browse_id:
        return None
    return {
        "browseId": browse_id,
        "name": artist_name,
        "subscribers": item.get('subscribers', ''),
        "thumbnails": _thumbnail_items(item.get('thumbnails', [])),
        "_score": _artist_match_score(query, artist_name),
    }


def _fetch_artist_candidates(query: str, limit: int) -> list[dict]:
    # Separate session: requests.Session is not guaranteed thread-safe.
    results = YTMusic().search(query, filter='artists', limit=max(limit * 2, 10))
    candidates = []
    for item in results:
        candidate = _artist_candidate_from_item(item, query)
        if candidate:
            candidates.append(candidate)
    return candidates


def _fetch_song_enrichment(query: str, limit: int) -> dict[str, dict]:
    results = YTMusic().search(query, filter='songs', limit=max(limit * 2, 20))
    enriched = {}
    for item in results:
        video_id = item.get('videoId')
        if not video_id:
            continue
        formatted = format_song_item(item, video_id)
        if formatted and formatted.get('artist') != 'Unknown Artist':
            enriched[video_id] = formatted
    return enriched


@app.route('/search-all')
def search_all():
    """Search all types: songs, artists, albums, playlists"""
    try:
        query = request.args.get('q', '').strip()
        limit = request.args.get('limit', 10, type=int)
        
        if not query:
            return jsonify({"error": "Query parameter 'q' is required"}), 400

        cache_key = _search_cache_key('search-all', query, limit)
        cached = _search_cache_get(cache_key)
        if cached is not None:
            return _cached_json(cached)

        logger.info(f"Searching all for: {query}")
        results = ytmusic.search(query, filter=None, limit=max(limit * 2, 20))
        
        songs = []
        artists = []
        artist_candidates = []
        albums = []
        playlists = []
        normalized_query = _normalized_artist_text(query)
        
        for item in results:
            rtype = item.get('resultType')
            
            if rtype == 'song':
                video_id = item.get('videoId')
                if video_id:
                    formatted = format_song_item(item, video_id)
                    if formatted:
                        songs.append(formatted)
            elif rtype == 'artist':
                candidate = _artist_candidate_from_item(item, query)
                if candidate:
                    artist_candidates.append(candidate)
                
            elif rtype == 'album':
                albums.append({
                    "browseId": item.get('browseId'),
                    "title": item.get('title', 'Unknown Album'),
                    "artists": item.get('artists', []),
                    "year": item.get('year', ''),
                    "type": item.get('type', 'Album'),
                    "thumbnails": _thumbnail_items(item.get('thumbnails', [])),
                })
                
            elif rtype == 'playlist':
                playlists.append({
                    "browseId": item.get('browseId'),
                    "title": item.get('title', 'Unknown Playlist'),
                    "author": item.get('author', ''),
                    "thumbnails": _thumbnail_items(item.get('thumbnails', [])),
                })
        
        # Both fixes are independent of the broad result: run them together so
        # the tunnel/YouTube latency is paid once instead of twice.
        close_candidates = [candidate for candidate in artist_candidates if candidate['_score'] >= 0.60]
        needs_artist_fallback = not close_candidates and len(normalized_query) > 2
        needs_song_enrichment = (
            len(normalized_query) >= 3
            and any(song.get('artist') == 'Unknown Artist' for song in songs)
        )

        if needs_artist_fallback or needs_song_enrichment:
            futures = {}
            with ThreadPoolExecutor(max_workers=2) as pool:
                if needs_artist_fallback:
                    futures['artist'] = pool.submit(_fetch_artist_candidates, query, limit)
                if needs_song_enrichment:
                    futures['songs'] = pool.submit(_fetch_song_enrichment, query, limit)

                for name, future in futures.items():
                    try:
                        result = future.result()
                    except Exception as e:
                        logger.warning(f"Search {name} fallback failed for {query}: {e}")
                        continue
                    if name == 'artist':
                        artist_candidates.extend(result)
                    else:
                        for index, song in enumerate(songs):
                            enriched = result.get(song.get('videoId'))
                            if song.get('artist') == 'Unknown Artist' and enriched:
                                songs[index] = enriched

        artist_candidates.sort(key=lambda candidate: candidate['_score'], reverse=True)
        best_artist_score = artist_candidates[0]['_score'] if artist_candidates else 0.0
        seen_artist_names = set()
        for candidate in artist_candidates:
            score = candidate.pop('_score', 0.0)
            normalized_name = _normalized_artist_text(candidate['name'])
            if score < max(0.60, best_artist_score - 0.12) or normalized_name in seen_artist_names:
                continue
            seen_artist_names.add(normalized_name)
            artists.append(candidate)
            if len(artists) >= min(limit, 5):
                break

        payload = {
            "songs": songs[:limit],
            "artists": artists[:min(limit, 5)],
            "albums": albums[:limit],
            "playlists": playlists[:limit],
        }
        _search_cache_set(cache_key, payload)
        return _cached_json(payload)
        
    except Exception as e:
        logger.error(f"Search-all error: {e}")
        return jsonify({"error": str(e)}), 500


if __name__ == '__main__':
    port = int(os.environ.get('PORT', 5000))
    logger.info(f"Starting SoftyFy YouTube Music Backend on port {port}")
    app.run(host="0.0.0.0", port=port, debug=False)
