css = r"""

/* Desktop YouTube Music-like polish (PC only) */
@media (min-width: 1024px) {
  .sonic-shell { background: #030303; }
  .sonic-shell::before, .sonic-shell::after { opacity: 0.2; }
  .sonic-sidebar {
    width: 240px;
    padding: 18px 12px 16px;
    border-right: 1px solid #1f1f1f;
    background: #030303;
    backdrop-filter: none;
  }
  .sonic-brand-mark { border-color: #2a2a2a; background: #1a1a1a; color: #ff4e45; }
  .sonic-brand-name { font-size: 20px; font-weight: 700; letter-spacing: -.02em; text-transform: none; }
  .sonic-brand-caption { display: none; }
  .sonic-side-label { margin: 24px 12px 10px; color: #8a8a8a; }
  .sonic-nav-link { min-height: 44px; border-radius: 10px; color: #f1f1f1; font-size: 14px; font-weight: 500; }
  .sonic-nav-link:hover { background: #1a1a1a; color: #fff; }
  .sonic-nav-link.is-active { background: #272727; color: #fff; }
  .sonic-nav-link.is-active::before { display: none; }
  .sonic-nav-link.is-active svg { color: #fff; }
  .sonic-side-footer { border-top-color: #1f1f1f; }
  .sonic-side-footer strong { color: #f1f1f1; }
  .sonic-side-footer span { color: #aaa; }

  .sonic-main { margin-left: 240px; padding-top: 12px; padding-bottom: 120px; background: #030303; }
  .sonic-main-inner { width: min(100% - 48px, 1680px); }
  .sonic-topbar { margin-bottom: 22px; min-height: 64px; }
  .sonic-topbar.yt-topbar { display: grid; grid-template-columns: 160px minmax(260px, 640px) 1fr; align-items: center; gap: 20px; }
  .yt-topbar-left { display: flex; align-items: center; min-width: 0; }
  .yt-topbar-brand { color: #f1f1f1; font-size: 22px; font-weight: 700; letter-spacing: -.03em; }
  .yt-topbar-search { display: flex; align-items: stretch; width: 100%; max-width: 640px; justify-self: center; }
  .yt-topbar-search-input {
    flex: 1; min-width: 0; height: 42px; padding: 0 18px;
    border: 1px solid #303030; border-right: 0; border-radius: 21px 0 0 21px;
    background: #121212; color: #f1f1f1; font-size: 15px; outline: none;
  }
  .yt-topbar-search-input::placeholder { color: #888; }
  .yt-topbar-search-input:focus { border-color: #1c62b9; box-shadow: inset 0 0 0 1px #1c62b9; }
  .yt-topbar-search-btn {
    width: 64px; display: grid; place-items: center; border: 1px solid #303030;
    border-radius: 0 21px 21px 0; background: #222; color: #f1f1f1; cursor: pointer;
  }
  .yt-topbar-search-btn:hover { background: #2a2a2a; }
  .yt-topbar-search-btn svg { width: 20px; height: 20px; }
  .yt-topbar-actions { display: flex; justify-content: flex-end; align-items: center; gap: 8px; }
  .yt-topbar-icon { width: 40px; height: 40px; display: grid; place-items: center; border: 0; border-radius: 50%; background: transparent; color: #f1f1f1; cursor: pointer; text-decoration: none; }
  .yt-topbar-icon:hover { background: #272727; }
  .yt-topbar-icon svg { width: 22px; height: 22px; }
  .yt-topbar-avatar { background: #2a2a2a; border: 1px solid #3a3a3a; }

  .metro-home { gap: 28px; }
  .metro-chip { min-height: 34px; padding: 0 14px; border: 0; border-radius: 8px; background: #272727; color: #f1f1f1; font-size: 13px; font-weight: 600; }
  .metro-chip:hover { background: #3a3a3a; }
  .metro-chip.is-selected { background: #f1f1f1; color: #0f0f0f; border-color: transparent; }
  .metro-section-heading { margin-bottom: 14px; }
  .metro-section-heading h1, .metro-section-heading h2 { color: #f1f1f1; font-family: var(--font-sans); font-size: 28px; font-weight: 800; letter-spacing: -.02em; }
  .metro-section-heading .sonic-eyebrow { color: #aaa; font-size: 11px; letter-spacing: .02em; text-transform: none; font-weight: 500; }
  .metro-more { color: #f1f1f1; background: transparent; border: 1px solid #3a3a3a; }
  .metro-more:hover { background: #272727; }

  .metro-quick-item { background: #1a1a1a; border-radius: 8px; }
  .metro-quick-item:hover { background: #272727; }
  .metro-quick-cover { border-radius: 6px; }
  .metro-quick-copy strong { color: #f1f1f1; }
  .metro-quick-copy span { color: #aaa; }

  .metro-song-card { width: 190px; }
  .metro-song-cover { width: 190px; height: 190px; border-radius: 10px; }
  .metro-song-card strong { color: #f1f1f1; font-size: 14px; }
  .metro-song-card > span:last-child { color: #aaa; font-size: 12px; }
  .metro-song-card:hover .metro-song-cover { filter: brightness(0.88); }

  .sonic-page-title { color: #f1f1f1; font-family: var(--font-sans); font-weight: 800; letter-spacing: -.03em; }
  .sonic-page-intro { color: #aaa; }
  .sonic-eyebrow { color: #aaa; }
  .sonic-empty { border-color: #2a2a2a; color: #aaa; background: #121212; border-radius: 12px; }
  .sonic-search-box { border-bottom-color: #303030; }
  .sonic-search-input { color: #f1f1f1; font-family: var(--font-sans); }
  .sonic-song-row:hover { background: #1a1a1a; }
  .sonic-track-main strong { color: #f1f1f1; }
  .sonic-track-main span, .sonic-track-album, .sonic-track-duration, .sonic-track-index { color: #aaa; }

  .sonic-playerbar { left: 260px; right: 16px; bottom: 12px; border: 1px solid #2a2a2a; border-radius: 12px; background: #212121; box-shadow: 0 8px 28px rgba(0,0,0,.45); backdrop-filter: none; }
  .sonic-playerbar::before { background: #ff4e45; }
  .sonic-play-button { background: #fff; color: #0f0f0f; }
  .sonic-play-button:hover { background: #f1f1f1; }
  .sonic-control-button.is-active { color: #fff; }
  .sonic-player-info span { color: #aaa; }
  .sonic-player-times { color: #aaa; }
}

/* Tablet fallback for new topbar markup */
@media (min-width: 768px) and (max-width: 1023px) {
  .sonic-topbar.yt-topbar { display: grid; grid-template-columns: 1fr minmax(180px, 1fr) auto; align-items: center; gap: 12px; }
  .yt-topbar-brand { color: #f1f1f1; font-size: 16px; font-weight: 700; }
  .yt-topbar-search { display: flex; width: 100%; }
  .yt-topbar-search-input { flex: 1; min-width: 0; height: 38px; padding: 0 12px; border: 1px solid #333; border-right: 0; border-radius: 19px 0 0 19px; background: #121212; color: #f1f1f1; }
  .yt-topbar-search-btn { width: 48px; display: grid; place-items: center; border: 1px solid #333; border-radius: 0 19px 19px 0; background: #222; color: #f1f1f1; }
  .yt-topbar-actions { display: flex; gap: 6px; justify-content: flex-end; }
  .yt-topbar-icon { width: 36px; height: 36px; display: grid; place-items: center; border: 0; border-radius: 50%; background: transparent; color: #f1f1f1; }
}
"""
from pathlib import Path
p = Path('frontend/src/index.css')
p.write_text(p.read_text(encoding='utf-8') + css, encoding='utf-8')
print('ok')
