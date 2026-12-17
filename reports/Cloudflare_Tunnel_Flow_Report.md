# SoftyFy - Cloudflare Tunnel & Free Edge Cache Flow Report

**Date:** 17 December 2026  
**Project:** SoftyFy  
**Branch:** `main`  
**Final commit:** `6524669` - `perf: cache search responses and add free edge cache worker`

---

## 1. Objective

- Make song search and fetching as fast as practically possible.
- Avoid repeated mobile -> tunnel -> YouTube round-trips.
- Keep the frontend API URL stable even though a TryCloudflare quick tunnel URL changes on every restart.
- Do everything on the **free plan** - no domain purchase, no paid Cloudflare plan.

---

## 2. Architecture before the work

| Layer | Location | Role |
|---|---|---|
| Frontend | Render | React app, `VITE_API_BASE` points to the backend URL |
| Backend | Termux on mobile | Flask + `ytmusicapi` + `yt-dlp`, listens on `127.0.0.1:5000` |
| Tunnel | Cloudflare quick tunnel | Exposes phone backend as random `https://xxxx.trycloudflare.com` |
| Upstream | YouTube Music | Metadata search and audio stream extraction |

Request flow:

```text
Phone browser -> Render frontend -> Cloudflare tunnel -> Termux backend -> YouTube
             -> backend -> tunnel -> Render -> phone
```

Cold search had to complete this full path. Repeat search also paid the same round-trip because nothing was cached at the edge.

---

## 3. Problems identified

### Search path

- Debounce was `320 ms` before a request was sent.
- `/search-all` used `limit * 4` results.
- Artist fallback and song-artist enrichment ran **sequentially**.
- No search cache existed on backend, frontend, or edge.
- Full-resolution thumbnails (`thumbnails[-1]`) were shipped in every result row.

### Playback path

- `/get-stream` ran `yt-dlp.extract_info` on every lookup.
- Frontend stream URL cache was in-memory only, 15 minutes, lost on reload.
- `/radio` fired together with play, sharing mobile bandwidth with stream lookup.

### Infrastructure path

- TryCloudflare quick tunnel URL changes on restart, so the Render environment variable had to be edited each time.
- Quick tunnel uses a Cloudflare-owned zone, so **Cache Rules / DNS / WAF are not available**.
- Origin `Cache-Control` alone does not reliably cache dynamic API paths on a quick tunnel; `cf-cache-status` stays `DYNAMIC`.

---

## 4. Phase 1 code changes (already pushed)

### `backend/main.py`

- Added `SEARCH_CACHE`, a 5-minute TTL in-memory cache with a max of 128 entries.
- Added `_search_cache_key`, `_search_cache_get`, `_search_cache_set`.
- Added `_cached_json` with:

```text
Cache-Control: public, max-age=60, s-maxage=300, stale-while-revalidate=600
```

- Cached `/search` and `/search-all` responses.
- Added `_thumbnail_items` / `_thumbnail_url` to pick a thumbnail near 320px instead of the largest asset.
- Added `_fetch_artist_candidates` and `_fetch_song_enrichment`.
- Both fallbacks now run in parallel with `ThreadPoolExecutor(max_workers=2)`.
- Broad search limit reduced from `limit * 4` to `max(limit * 2, 20)`.

### Frontend

- `src/services/ytMusicApi.ts`: added a 5-minute `Map` cache with stale-while-revalidate for `searchAll`.
- `src/pages/Search.tsx`: debounce reduced from `320 ms` to `180 ms`.
- `index.html`: added `<link rel="preconnect" href="https://i.ytimg.com" crossorigin />`.

### Verification done at this stage

- `python -m py_compile main.py` passed.
- `npm run build` passed.
- Local `/search-all` called twice: first hit YouTube, second served from cache with the new headers.

---

## 5. Why a normal Cloudflare Cache Rule was rejected

A paid/named tunnel with an owned domain would allow Cache Rules. The user explicitly chose **no domain and 100% free**, so the following were ruled out:

- Named tunnel + custom domain - needs a paid domain.
- Cloudflare dashboard Cache Rule on `trycloudflare.com` - impossible, zone is not owned.
- Page Rules on quick tunnel - not available.

A free alternative was required that still gives:

- a stable public URL,
- edge caching,
- automatic handling of changing tunnel URLs.

---

## 6. Chosen solution - Cloudflare Worker + KV + TryCloudflare

### Stable entry point

```text
https://softyfy-search.newapple10300.workers.dev
```

Render was set once:

```text
VITE_API_BASE=https://softyfy-search.newapple10300.workers.dev
```

This URL never changes. The frontend no longer cares what the tunnel URL is.

### Worker behaviour

- Accepts `GET /search` and `GET /search-all`.
- Forwards to the current origin stored in KV.
- Caches successful responses in the Cloudflare Cache API for 300 seconds.
- Cache key includes the full URL, query string, and a `GENERATION` value.
- Returns `x-softyfy-cache: MISS` or `HIT` for verification.
- Adds CORS headers for Render -> `workers.dev` requests.
- Handles `OPTIONS` preflight.
- Non-GET requests (`POST` / `DELETE` used by rooms, and `HEAD`) are passed straight through; only GET searches are cached.

### Protected origin update endpoint

```text
GET /__set_origin?token=...&origin=https://xxxx.trycloudflare.com
```

- Validates `SET_ORIGIN_TOKEN`.
- Validates that origin matches `*.trycloudflare.com`.
- Writes `ORIGIN` to KV.
- Increments `GENERATION`, which invalidates old cached entries.

### KV bindings

| Type | Name | Purpose |
|---|---|---|
| KV namespace | `SOFTYFY_KV` | Stores `ORIGIN` and `GENERATION` |
| Secret | `SET_ORIGIN_TOKEN` | Protects `/__set_origin` |
| Variable | `ORIGIN` | Fallback origin (must be single-line, no trailing slash) |

---

## 7. Cloudflare dashboard steps performed

1. Created a free Cloudflare account.
2. Workers & Pages -> Create application -> Worker -> Start with Hello World.
3. Worker name: `softyfy-search`.
4. Replaced template code with `cloudflare-worker/search-cache.worker.js` and deployed.
5. Created KV namespace `softyfy-kv`.
6. Bound it to the Worker as `SOFTYFY_KV`.
7. Added secret `SET_ORIGIN_TOKEN`.
8. Added variable `ORIGIN`.
9. Ignored the `wrangler.jsonc / wrangler.toml` sync notice - deployment was done from the dashboard, not the CLI.

### Important correction during setup

The first `ORIGIN` value contained a line break:

```text
https://regional-msg-organic-combi

ned.trycloudflare.com
```

It was corrected to one line:

```text
https://regional-msg-organic-combined.trycloudflare.com
```

Later, the final working origin became:

```text
https://twisted-prospect-ranch-caught.trycloudflare.com
```

---

## 8. Termux setup and fixes

### Backend

```bash
cd "$HOME/SoftyFy/backend" && python main.py
```

Health check:

```bash
curl -s http://127.0.0.1:5000/health
```

### Cloudflared

The pre-downloaded binary `cloudflared-Linux-arm64` failed with:

```text
lookup api.trycloudflare.com on [::1]:53: read udp ... connection refused
```

Cause: it used Android system DNS at `[::1]:53`, not the Termux resolver file.

Fix applied:

```bash
rm -f "$PREFIX/etc/resolv.conf"
printf "nameserver 1.1.1.1\nnameserver 8.8.8.8\n" > "$PREFIX/etc/resolv.conf"
ping -c 1 api.trycloudflare.com
```

Then installed the Termux-package cloudflared:

```bash
pkg install -y cloudflared
cloudflared tunnel --url http://127.0.0.1:5000
```

Note: a space in `http://127.0.0.1: 5000` was also corrected to `http://127.0.0.1:5000`.

### Final tunnel URL

```text
https://twisted-prospect-ranch-caught.trycloudflare.com
```

Pushed to the Worker:

```bash
curl -fsS --get "https://softyfy-search.newapple10300.workers.dev/__set_origin" \
  --data-urlencode "token=softyfy_8f3a9c2e7b14d6a0c5e91f7b2d4a6c83" \
  --data-urlencode "origin=https://twisted-prospect-ranch-caught.trycloudflare.com"
```

---

## 9. Verification and results

Test command (GET, not HEAD):

```bash
curl -s -D - -o /dev/null \
  "https://softyfy-search.newapple10300.workers.dev/search-all?q=arjit%20singh&limit=10" \
  | grep -i x-softyfy-cache
```

Results:

| Request | Header |
|---|---|
| First request | `x-softyfy-cache: MISS` |
| Second identical request | `x-softyfy-cache: HIT` |

Important notes:

- A warm cache can show `HIT` on the first test because the same query was tested earlier. Use a new query, or re-run `/__set_origin` to bump `GENERATION`, for a clean MISS/HIT check.
- `curl -I` sends `HEAD` and returns `405`; use `curl -s -D - -o /dev/null` instead.
- The Render environment value had a trailing slash at one point. It was removed because `API_BASE + '/search-all'` would become `//search-all`, breaking both routing and cache matching.

Final verification:

- `npm run build` passed after final source changes.
- `git status --short` was clean after commit.
- `git push origin main` succeeded: `eb91f7d..6524669`.

---

## 10. Final state and runbook

### Files added or changed

| File | Change |
|---|---|
| `backend/main.py` | Search TTL cache, parallel fallbacks, smaller thumbnails, cache headers |
| `frontend/index.html` | Preconnect to `i.ytimg.com` |
| `frontend/src/pages/Search.tsx` | Debounce 320 ms -> 180 ms |
| `frontend/src/services/ytMusicApi.ts` | Client search cache with stale-while-revalidate |
| `cloudflare-worker/search-cache.worker.js` | Free edge cache Worker |
| `cloudflare-worker/start-tunnel.sh` | Auto origin update on tunnel restart |
| `cloudflare-worker/README.md` | Setup and verification guide |

### Standard restart procedure

Session 1 - backend:

```bash
pkill -f "main.py"
cd "$HOME/SoftyFy" && git pull
cd "$HOME/SoftyFy/backend" && python main.py
```

Session 2 - tunnel:

```bash
export WORKER_URL="https://softyfy-search.newapple10300.workers.dev"
export SET_ORIGIN_TOKEN="softyfy_8f3a9c2e7b14d6a0c5e91f7b2d4a6c83"
bash "$HOME/SoftyFy/cloudflare-worker/start-tunnel.sh"
```

The script finds the new tunnel URL, calls `/__set_origin`, bumps `GENERATION`, and keeps the frontend URL unchanged.

### If DNS error returns after phone reboot

Reapply:

```bash
rm -f "$PREFIX/etc/resolv.conf"
printf "nameserver 1.1.1.1\nnameserver 8.8.8.8\n" > "$PREFIX/etc/resolv.conf"
```

Then start the tunnel again.

---

## 11. Known limits and future work

- The **first cold search** still depends on the phone reaching YouTube. It cannot be 0 ms.
- The true maximum would require moving the backend off the phone (same region as the edge / Render) or a named tunnel with a paid domain and edge cache rules.
- Suggested future phases:
  - Backend stream URL cache and prefetch of next 1-2 songs.
  - Defer `/radio` until playback has started.
  - Earlier next-song warm-up (10 s -> 4-5 s).
  - Threaded Gunicorn and yt-dlp tuning.

---

## 12. Operational lessons

- In a shell, one line means one command; use `&&` or a new line.
- `ls` is letter L + s, not digit `1` + s.
- Copy URLs with no spaces, no line breaks, and no trailing slash.
- Keep the tunnel tab open; closing it changes the URL on restart.
- Use `GET` with header dump for cache tests; room `POST`/`DELETE` calls pass through to Flask.
- Only one backend and one tunnel should run at a time.

---

**End of report**
