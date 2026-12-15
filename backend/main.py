#!/usr/bin/env python3
"""
YouTube Music Backend for SoftyFy
Provides search and streaming via ytmusicapi + yt-dlp
"""
import os
import logging
from flask import Flask, request, jsonify
from flask_cors import CORS
from ytmusicapi import YTMusic
import yt_dlp

# Configure logging
logging.basicConfig(level=logging.INFO)
logger = logging.getLogger(__name__)

app = Flask(__name__)
CORS(app)

# Initialize YTMusic
ytmusic = YTMusic()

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
    'socket_timeout': 30,
}

@app.route('/health')
def health_check():
    """Health check endpoint"""
    return jsonify({"status": "ok", "service": "SoftyFy YouTube Music Backend"})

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

            # Get thumbnails
            thumbnails = item.get('thumbnails', [])
            thumb_url = thumbnails[-1]['url'] if thumbnails else f"https://i.ytimg.com/vi/{video_id}/hqdefault.jpg"

            # Duration parsing
            duration_text = item.get('duration', '0:00')
            duration_sec = parse_duration(duration_text)

            songs.append({
                "videoId": video_id,
                "title": item.get('title', 'Unknown Title'),
                "artist": item.get('artists', [{}])[0].get('name', 'Unknown Artist'),
                "album": item.get('album', {}).get('name', '') if item.get('album') else '',
                "duration": duration_text,
                "durationSec": duration_sec,
                "thumbnail": thumb_url,
                "viewCount": item.get('viewCount', 0),
            })

        logger.info(f"Found {len(songs)} songs for query: {query}")
        return jsonify({"songs": songs})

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

    try:
        logger.info(f"Getting stream for video: {video_id}")

        with yt_dlp.YoutubeDL(YDL_OPTS) as ydl:
            info = ydl.extract_info(f"https://www.youtube.com/watch?v={video_id}", download=False)

            if not info:
                return jsonify({"error": "Could not extract video info"}), 404

            # Get the best audio format URL
            formats = info.get('formats', [])
            audio_formats = [f for f in formats if f.get('acodec') != 'none' and f.get('vcodec') == 'none']

            if not audio_formats:
                # Fallback to any format with audio
                audio_formats = [f for f in formats if f.get('acodec') != 'none']

            if not audio_formats:
                return jsonify({"error": "No audio format found"}), 404

            # Sort by bitrate (highest first)
            audio_formats.sort(key=lambda x: x.get('abr', 0) or x.get('tbr', 0) or 0, reverse=True)
            best_audio = audio_formats[0]

            stream_url = best_audio.get('url')
            if not stream_url:
                return jsonify({"error": "No stream URL in selected format"}), 404

            logger.info(f"Stream URL retrieved for {video_id}")
            return jsonify({
                "streamUrl": stream_url,
                "format": best_audio.get('ext', 'm4a'),
                "bitrate": best_audio.get('abr') or best_audio.get('tbr'),
                "title": info.get('title', ''),
                "duration": info.get('duration', 0),
            })

    except Exception as e:
        logger.error(f"Stream error for {video_id}: {e}")
        return jsonify({"error": str(e)}), 500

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
        with yt_dlp.YoutubeDL(YDL_OPTS) as ydl:
            info = ydl.extract_info(f"https://www.youtube.com/watch?v={video_id}", download=False)
            formats = info.get('formats', [])
            audio_formats = [f for f in formats if f.get('acodec') != 'none' and f.get('vcodec') == 'none']
            audio_formats.sort(key=lambda x: x.get('abr', 0) or x.get('tbr', 0) or 0, reverse=True)
            stream_url = audio_formats[0].get('url') if audio_formats else None

        thumbnails = video_details.get('thumbnail', {}).get('thumbnails', [])
        thumb_url = thumbnails[-1]['url'] if thumbnails else f"https://i.ytimg.com/vi/{video_id}/hqdefault.jpg"

        duration_sec = int(video_details.get('lengthSeconds', 0))

        return jsonify({
            "videoId": video_id,
            "title": video_details.get('title', 'Unknown Title'),
            "artist": video_details.get('author', 'Unknown Artist'),
            "album": song.get('album', {}).get('name', '') if song.get('album') else '',
            "durationSec": duration_sec,
            "thumbnail": thumb_url,
            "streamUrl": stream_url,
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


def format_song_item(item: dict, video_id: str) -> dict | None:
    """Format a song item from various YTMusic responses"""
    if item.get('resultType') and item.get('resultType') != 'song':
        return None
    
    if not video_id:
        return None
    
    thumbnails = item.get('thumbnails', [])
    thumb_url = thumbnails[-1]['url'] if thumbnails else f"https://i.ytimg.com/vi/{video_id}/hqdefault.jpg"
    
    duration_text = item.get('duration', '0:00')
    duration_sec = parse_duration(duration_text)
    
    artist_name = 'Unknown Artist'
    artists = item.get('artists', [])
    if artists:
        artist_name = artists[0].get('name', 'Unknown Artist')
    
    album_name = ''
    album = item.get('album')
    if album:
        album_name = album.get('name', '')
    
    return {
        "videoId": video_id,
        "title": item.get('title', 'Unknown Title'),
        "artist": artist_name,
        "album": album_name,
        "duration": duration_text,
        "durationSec": duration_sec,
        "thumbnail": thumb_url,
        "viewCount": item.get('viewCount', 0),
    }


# =============================================================================
# PHASE 2: Extended Catalog Endpoints
# =============================================================================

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
                    formatted = format_song_item(item, video_id)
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
                related.append({
                    "browseId": rel.get('browseId'),
                    "name": rel.get('name', 'Unknown Artist'),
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
                        "browseId": browse_id,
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
        watch_playlist = ytmusic.get_watch_playlist(video_id, limit=50)
        
        tracks = []
        if 'tracks' in watch_playlist:
            for item in watch_playlist['tracks']:
                vid = item.get('videoId')
                if vid:
                    formatted = format_song_item(item, vid)
                    if formatted:
                        tracks.append(formatted)
        
        return jsonify({
            "videoId": video_id,
            "tracks": tracks,
        })
        
    except Exception as e:
        logger.error(f"Radio error for {video_id}: {e}")
        return jsonify({"error": str(e)}), 500


@app.route('/search-all')
def search_all():
    """Search all types: songs, artists, albums, playlists"""
    try:
        query = request.args.get('q', '').strip()
        limit = request.args.get('limit', 10, type=int)
        
        if not query:
            return jsonify({"error": "Query parameter 'q' is required"}), 400
        
        logger.info(f"Searching all for: {query}")
        results = ytmusic.search(query, filter=None, limit=limit * 4)
        
        songs = []
        artists = []
        albums = []
        playlists = []
        
        for item in results:
            rtype = item.get('resultType')
            
            if rtype == 'song':
                video_id = item.get('videoId')
                if video_id:
                    formatted = format_song_item(item, video_id)
                    if formatted:
                        songs.append(formatted)
                        
            elif rtype == 'artist':
                artists.append({
                    "browseId": item.get('browseId'),
                    "name": item.get('name', 'Unknown Artist'),
                    "subscribers": item.get('subscribers', ''),
                    "thumbnails": item.get('thumbnails', []),
                })
                
            elif rtype == 'album':
                albums.append({
                    "browseId": item.get('browseId'),
                    "title": item.get('title', 'Unknown Album'),
                    "artists": item.get('artists', []),
                    "year": item.get('year', ''),
                    "type": item.get('type', 'Album'),
                    "thumbnails": item.get('thumbnails', []),
                })
                
            elif rtype == 'playlist':
                playlists.append({
                    "browseId": item.get('browseId'),
                    "title": item.get('title', 'Unknown Playlist'),
                    "author": item.get('author', ''),
                    "thumbnails": item.get('thumbnails', []),
                })
        
        return jsonify({
            "songs": songs[:limit],
            "artists": artists[:limit],
            "albums": albums[:limit],
            "playlists": playlists[:limit],
        })
        
    except Exception as e:
        logger.error(f"Search-all error: {e}")
        return jsonify({"error": str(e)}), 500


if __name__ == '__main__':
    port = int(os.environ.get('PORT', 5000))
    logger.info(f"Starting SoftyFy YouTube Music Backend on port {port}")
    app.run(host='0.0.0.0', port=port, debug=True)