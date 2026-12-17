/**
 * SoftyFy free edge cache — Cloudflare Workers, no custom domain needed.
 *
 * Frontend always calls the stable *.workers.dev URL. The Worker forwards the
 * request to the current TryCloudflare origin and caches /search + /search-all
 * responses for 5 minutes. When the tunnel restarts, start-tunnel.sh pushes the
 * new origin into KV and bumps GENERATION, so stale cache entries are ignored.
 */

const CACHE_NAME = 'softyfy-search';
const CACHE_TTL_SECONDS = 300;

const CORS_HEADERS = {
  'Access-Control-Allow-Origin': '*',
  'Access-Control-Allow-Methods': 'GET, POST, DELETE, OPTIONS',
  'Access-Control-Allow-Headers': 'Content-Type, ngrok-skip-browser-warning',
  'Access-Control-Max-Age': '86400',
};

function withCors(response, extra = {}) {
  const headers = new Headers(response.headers);
  for (const [key, value] of Object.entries(CORS_HEADERS)) headers.set(key, value);
  for (const [key, value] of Object.entries(extra)) headers.set(key, value);
  return new Response(response.body, {
    status: response.status,
    statusText: response.statusText,
    headers,
  });
}

function isSearchRequest(pathname) {
  return pathname === '/search' || pathname === '/search-all';
}

async function getOrigin(env) {
  const fromKv = env.SOFTYFY_KV ? await env.SOFTYFY_KV.get('ORIGIN') : null;
  return (fromKv || env.ORIGIN || '').trim().replace(/\/+$/, '');
}

export default {
  async fetch(request, env, ctx) {
    const url = new URL(request.url);

    if (request.method === 'OPTIONS') {
      return new Response(null, { status: 204, headers: CORS_HEADERS });
    }

    // Called by start-tunnel.sh after every TryCloudflare restart.
    if (url.pathname === '/__set_origin') {
      const token = url.searchParams.get('token');
      const origin = (url.searchParams.get('origin') || '').trim().replace(/\/+$/, '');

      if (!env.SET_ORIGIN_TOKEN || token !== env.SET_ORIGIN_TOKEN) {
        return withCors(new Response('Unauthorized', { status: 401 }));
      }
      if (!/^https:\/\/[a-z0-9.-]+\.trycloudflare\.com$/i.test(origin)) {
        return withCors(new Response('Invalid origin', { status: 400 }));
      }

      const previous = env.SOFTYFY_KV ? await env.SOFTYFY_KV.get('GENERATION') : null;
      const generation = String((Number(previous) || 0) + 1);
      await env.SOFTYFY_KV.put('ORIGIN', origin);
      await env.SOFTYFY_KV.put('GENERATION', generation);

      return withCors(
        new Response(JSON.stringify({ ok: true, origin, generation }), {
          status: 200,
          headers: { 'Content-Type': 'application/json' },
        }),
      );
    }

    const origin = await getOrigin(env);
    if (!origin) {
      return withCors(
        new Response('Origin is not configured. Run start-tunnel.sh on Termux.', { status: 503 }),
      );
    }

    const upstreamUrl = new URL(`${origin}${url.pathname}${url.search}`);
    const headers = new Headers(request.headers);
    headers.delete('host');
    headers.set('ngrok-skip-browser-warning', 'true');
    if (!headers.has('Accept')) headers.set('Accept', 'application/json');

    const upstreamInit = { method: request.method, headers };
    if (request.method !== 'GET' && request.method !== 'HEAD') {
      upstreamInit.body = await request.arrayBuffer();
    }
    const upstreamRequest = new Request(upstreamUrl.toString(), upstreamInit);

    // Only GET search responses are cached. Rooms and every other API call
    // (POST/DELETE included) pass straight through to the Flask backend.
    if (!isSearchRequest(url.pathname) || request.method !== 'GET') {
      return withCors(await fetch(upstreamRequest));
    }

    const cache = await caches.open(CACHE_NAME);
    const generation = env.SOFTYFY_KV ? await env.SOFTYFY_KV.get('GENERATION') : null;
    const keyUrl = new URL(url.toString());
    keyUrl.searchParams.set('__sf_gen', generation || '0');
    const cacheKey = new Request(keyUrl.toString(), { method: 'GET' });

    const hit = await cache.match(cacheKey);
    if (hit) {
      return withCors(hit, { 'X-Softyfy-Cache': 'HIT' });
    }

    const response = await fetch(upstreamRequest);
    if (response.ok) {
      const stored = new Response(response.clone().body, response);
      stored.headers.set('Cache-Control', `public, max-age=${CACHE_TTL_SECONDS}`);
      ctx.waitUntil(cache.put(cacheKey, stored));
    }

    return withCors(response, { 'X-Softyfy-Cache': 'MISS' });
  },
};
