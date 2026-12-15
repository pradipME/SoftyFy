css = r"""

/* Mobile black+red YouTube-like theme override */
@media (max-width: 767px) {
  :root {
    --metro-accent: #ff4e45;
    --metro-surface: #1a1a1a;
    --metro-surface-2: #242424;
    --metro-muted: #aaaaaa;
    --color-accent: #ff4e45;
    --color-accent-strong: #ff6a62;
    --color-accent-soft: #ff8a84;
  }
  body { background-color: #030303; }
  .sonic-shell { background: #030303; }
  .sonic-main { background: #030303; }
  .metro-page-name { color: #f1f1f1; }
  .metro-mobile-actions a, .metro-mobile-actions button { color: #f1f1f1; }
  .metro-chip { background: #272727; color: #f1f1f1; border-color: transparent; }
  .metro-chip.is-selected { background: #f1f1f1; color: #0f0f0f; border-color: transparent; }
  .metro-section-heading h1, .metro-section-heading h2 { color: #f1f1f1; }
  .metro-section-heading .sonic-eyebrow { color: #aaaaaa; }
  .metro-more { color: #f1f1f1; }
  .metro-quick-item { background: #1a1a1a; }
  .metro-quick-item.is-current { background: #2a1a1a; }
  .metro-quick-overlay strong { color: #fff; }
  .metro-quick-overlay span { color: #d0d0d0; }
  .metro-page-dots i { background: #555; }
  .metro-page-dots i.is-active { background: #ff4e45; }
  .metro-album-card > strong, .metro-song-card strong { color: #f1f1f1; }
  .metro-album-card > span:last-child, .metro-song-card > span:last-child, .metro-album-tile-title small { color: #aaaaaa; }
  .metro-album-tile { background: #1a1a1a; }
  .metro-song-playing { background: #ff4e45; box-shadow: 0 0 0 4px #1a1a1aaa; }
  .sonic-bottom-nav { background: #0f0f0f; border-top-color: #ffffff14; }
  .sonic-mobile-link { color: #aaaaaa; }
  .sonic-mobile-link.is-active { color: #ff4e45; }
  .sonic-mobile-link.is-active span:not(.sr-only) { color: #ff4e45; }
  .metro-nav-indicator { background: #2a1515; }
  .sonic-mobile-player { background: #1f1f1f; border-color: #333; box-shadow: 0 6px 20px #000a; }
  .sonic-mobile-player .sonic-player-art-transition { background: conic-gradient(from -90deg, #ff4e45 var(--cover-progress,0%), #444 0); }
  .sonic-mobile-player .sonic-player-info strong { color: #f1f1f1; }
  .sonic-mobile-player .sonic-player-info span { color: #aaaaaa; }
  .metro-mini-action { background: #2a2a2a; border-color: #444; color: #f1f1f1; }
  .metro-mini-action:active, .metro-mini-action:hover { background: #3a1a1a; border-color: #ff4e45; color: #fff; }

  .sonic-now-playing { background: #0a0a0a; }
  .metro-now-label span { color: #f1f1f1; }
  .metro-now-label small { color: #aaaaaa; }
  .sonic-now-close { color: #aaaaaa; }
  .sonic-now-title { color: #f1f1f1; }
  .sonic-now-artist { color: #cccccc; }
  .metro-now-song-actions { background: #f1f1f1; }
  .metro-now-song-actions button { color: #111; }
  .metro-now-song-actions .is-liked { color: #ff4e45; }
  .sonic-now-play-column .scrubber { background: linear-gradient(to right, #ff4e45 var(--fill,0%), #3a3a3a var(--fill,0%)); }
  .sonic-player-times { color: #aaaaaa; }
  .sonic-now-transport .sonic-control-button { background: #242424; color: #f1f1f1; }
  .sonic-now-transport .sonic-play-button { background: #f1f1f1; color: #0f0f0f; }
  .metro-play-label { color: #111; }
  .metro-now-tools > button { border-color: #444; color: #dddddd; }
  .metro-now-tools > button.is-active { color: #ff4e45; border-color: #ff4e45; }
  .metro-now-tools > .metro-more-button { background: #f1f1f1; color: #111; }
  .metro-queue-panel { background: #161616; border-color: #333; }
  .metro-queue-panel h3 { color: #ff4e45; }
  .metro-queue-panel > p, .metro-queue-item small { color: #aaaaaa; }
  .metro-queue-item strong { color: #f1f1f1; }

  .metro-playback-sheet { background: #181818; border-color: #333; color: #f1f1f1; }
  .metro-playback-sheet-handle { background: #666; }
  .metro-playback-sheet-track small { color: #aaaaaa; }
  .metro-sheet-volume { border-color: #333; }
  .metro-sheet-volume button { color: #f1f1f1; }
  .metro-sheet-volume input { accent-color: #ff4e45; }
  .metro-playback-sheet-actions button { background: #242424; border-color: #3a3a3a; color: #f1f1f1; }
  .metro-playback-sheet-quality { border-top-color: #333; }
  .metro-playback-sheet-quality .sonic-quality-label { color: #aaaaaa; }

  .metro-album-detail h1 { color: #f1f1f1; }
  .metro-album-source { color: #ff4e45; }
  .metro-album-meta, .metro-album-description { color: #aaaaaa; }
  .metro-album-like, .metro-album-more { background: #242424; color: #f1f1f1; }
  .metro-album-like.is-liked { color: #ff4e45; }
  .metro-album-play-all { background: #ff4e45; color: #fff; }
  .metro-album-track-num, .metro-album-track-main small, .metro-album-track-time { color: #aaaaaa; }
  .metro-album-track-main strong { color: #f1f1f1; }
  .metro-album-track-row.is-current .metro-album-track-main strong { color: #ff4e45; }
  .metro-album-track-more { color: #aaaaaa; }
  .metro-album-toolbar button, .metro-album-toolbar a { color: #f1f1f1; }
  .sonic-search-box { background: #1a1a1a; border-color: #333; }
  .sonic-search-input { color: #f1f1f1; }
  .sonic-search-input::placeholder { color: #777; }
}
"""
from pathlib import Path
p = Path('frontend/src/index.css')
p.write_text(p.read_text(encoding='utf-8') + css, encoding='utf-8')
print('ok')
