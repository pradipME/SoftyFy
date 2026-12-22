package com.softyfy.app.util

object Constants {
    /** Fixed free Cloudflare Worker entry point. No trailing slash. */
    const val API_BASE = "https://softyfy-search.newapple10300.workers.dev"

    /** Required so TryCloudflare does not show its browser check page. */
    const val TUNNEL_SKIP_HEADER = "ngrok-skip-browser-warning"
    const val TUNNEL_SKIP_VALUE = "true"

    /** Static file in the public repo — not a backend endpoint. */
    const val VERSION_URL = "https://raw.githubusercontent.com/pradipME/SoftyFy/main/version.json"

    const val PLAYBACK_SESSION_ID = "softyfy_playback"
    const val DEEP_LINK_NOW_PLAYING = "softyfy://now-playing"
}
