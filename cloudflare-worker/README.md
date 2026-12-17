# SoftyFy free edge cache (no domain needed)

Cloudflare Workers + KV + TryCloudflare. Everything below is on the free plan.

## 1. Create the Worker

1. Cloudflare Dashboard → **Workers & Pages → Create → Worker**.
2. Paste `search-cache.worker.js` and deploy.
3. Copy the stable URL, e.g. `https://softyfy-search.<your-subdomain>.workers.dev`.

## 2. Add KV + secret (free)

In the Worker → **Settings → Variables and Bindings**:

| Type | Name | Value |
|---|---|---|
| KV namespace binding | `SOFTYFY_KV` | Create a namespace, e.g. `softyfy-kv` |
| Secret | `SET_ORIGIN_TOKEN` | Any long random string |
| Variable | `ORIGIN` | Current `https://xxxx.trycloudflare.com` (fallback until the script runs) |

KV free tier is more than enough: this app writes only when the tunnel restarts.

## 3. Point the frontend at the Worker (one time only)

In Render, set:

```text
VITE_API_BASE=https://softyfy-search.<your-subdomain>.workers.dev
```

Rebuild/redeploy the frontend. **This URL never changes again**, even if the tunnel URL changes.

## 4. Run the tunnel on Termux

Backend must already be on `http://127.0.0.1:5000`.

```bash
pkg install cloudflared curl
export WORKER_URL="https://softyfy-search.<your-subdomain>.workers.dev"
export SET_ORIGIN_TOKEN="same-random-string-as-worker-secret"
bash start-tunnel.sh
```

On every restart, the script finds the new `*.trycloudflare.com` URL and calls
`/__set_origin`. It also bumps `GENERATION`, so old cache entries are skipped.

## 5. Verify

Search once, then search the same term again. In DevTools → Network, response headers:

```text
x-softyfy-cache: HIT
```

First call shows `MISS`. That means the edge cache is working.

## What is cached

Only `GET /search` and `GET /search-all`, for 5 minutes, with the full query
string in the cache key. Streaming, radio, and all non-GET requests (rooms use
`POST` and `DELETE`) pass straight through to the Flask backend.
