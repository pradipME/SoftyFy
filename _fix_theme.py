from pathlib import Path
p = Path(r"C:\Projects\SoftyFy\frontend\src\index.css")
s = p.read_text(encoding='utf-8', errors='replace')
repls = [
    ("  :root { --metro-accent: #d8c777; --metro-surface: #211f15; --metro-surface-2: #2a281d; --metro-muted: #c0b99d; --color-accent: #d8c777; --color-accent-strong: #eadb91; --color-accent-soft: #e2d58c; }",
     "  :root { --metro-accent: #ff4e45; --metro-surface: #1a1a1a; --metro-surface-2: #242424; --metro-muted: #aaaaaa; --color-accent: #ff4e45; --color-accent-strong: #ff6a62; --color-accent-soft: #ff8a84; }"),
    ("  .metro-mobile-actions a, .metro-mobile-actions button { display: grid; width: 39px; height: 42px; place-items: center; border: 0; border-radius: 50%; background: transparent; color: #c6c0a5; }",
     "  .metro-mobile-actions a, .metro-mobile-actions button { display: grid; width: 40px; height: 40px; place-items: center; border: 0; border-radius: 50%; background: transparent; color: #f1f1f1; }"),
    ("  .metro-chip.is-selected { border-color: transparent; background: #3b3823; color: #eadb8e; }",
     "  .metro-chip.is-selected { border-color: transparent; background: #f1f1f1; color: #0f0f0f; }"),
    ("  .metro-section-heading h1, .metro-section-heading h2 { color: #d7c875; font-size: 24px; font-weight: 650; }",
     "  .metro-section-heading h1, .metro-section-heading h2 { color: #f1f1f1; font-size: 24px; font-weight: 650; }"),
    ("  .metro-quick-item { position: relative; display: block; min-width: 0; min-height: 0; aspect-ratio: 1; padding: 0; border-radius: 5px; background: #201e14; }",
     "  .metro-quick-item { position: relative; display: block; min-width: 0; min-height: 0; aspect-ratio: 1; padding: 0; border-radius: 6px; background: #1a1a1a; }"),
    ("  .sonic-bottom-nav { grid-template-columns: repeat(4,1fr); padding: 7px 10px max(env(safe-area-inset-bottom),8px); border-top: 1px solid #eee3bd0d; background: #201e14; }",
     "  .sonic-bottom-nav { grid-template-columns: repeat(4,1fr); padding: 8px 14px max(env(safe-area-inset-bottom),8px); border-top: 1px solid #ffffff14; background: #0f0f0f; }"),
    ("  .sonic-mobile-link { min-height: 58px; gap: 4px; color: #b4ad92; font-size: 12px; }",
     "  .sonic-mobile-link { min-height: 56px; gap: 5px; color: #aaaaaa; font-size: 11px; padding: 6px 4px; }"),
    ("  .sonic-mobile-link.is-active { color: #e2d07e; }",
     "  .sonic-mobile-link.is-active { color: #ff4e45; }"),
    ("  .sonic-mobile-link.is-active span:not(.sr-only) { color: #e6d58d; }",
     "  .sonic-mobile-link.is-active span:not(.sr-only) { color: #ff4e45; }"),
    ("  .metro-nav-indicator { position: absolute; top: 0; left: calc(50% - 34px); z-index: -1; width: 68px; height: 30px; border-radius: 999px; background: #3b3823; }",
     "  .metro-nav-indicator { position: absolute; top: 4px; left: 50%; transform: translateX(-50%); z-index: -1; width: 56px; height: 30px; border-radius: 999px; background: #2a1515; }"),
    ("  .sonic-mobile-player { right: 13px; bottom: calc(82px + env(safe-area-inset-bottom)); left: 13px; min-height: 74px; grid-template-columns: minmax(0,1fr) 44px; padding-right: 12px; border: 1px solid #4a4633; border-radius: 999px; background: #201e14; box-shadow: 0 5px 18px #0008; }",
     "  .sonic-mobile-player { right: 12px; bottom: calc(80px + env(safe-area-inset-bottom)); left: 12px; min-height: 72px; grid-template-columns: minmax(0,1fr) 44px; padding-right: 12px; border: 1px solid #333; border-radius: 999px; background: #1f1f1f; box-shadow: 0 6px 20px #000a; }"),
    ("  .sonic-mobile-player .sonic-player-art-transition { width: 55px; height: 55px; padding: 3px; border-radius: 50%; background: conic-gradient(from -90deg, var(--metro-accent) var(--cover-progress,0%), #5c5331 0); }",
     "  .sonic-mobile-player .sonic-player-art-transition { width: 55px; height: 55px; padding: 3px; border-radius: 50%; background: conic-gradient(from -90deg, #ff4e45 var(--cover-progress,0%), #444 0); }"),
    ("  .metro-mini-action { display: grid; width: 36px; height: 36px; place-items: center; justify-self: center; border: 1px solid #504a35; border-radius: 50%; background: #29271c; color: #e8e1cb; transition: background .2s ease, color .2s ease, border-color .2s ease; }",
     "  .metro-mini-action { display: grid; width: 38px; height: 38px; place-items: center; justify-self: center; border: 1px solid #444; border-radius: 50%; background: #2a2a2a; color: #f1f1f1; transition: background .2s ease, color .2s ease, border-color .2s ease; }"),
    ("  .metro-mini-action:active { background: #3b3823; }",
     "  .metro-mini-action:active { background: #3a1a1a; border-color: #ff4e45; }"),
    ("  .metro-song-playing { position: absolute; right: 8px; bottom: 8px; width: 9px; height: 9px; border-radius: 50%; background: var(--metro-accent); box-shadow: 0 0 0 4px #201e14aa; }",
     "  .metro-song-playing { position: absolute; right: 8px; bottom: 8px; width: 9px; height: 9px; border-radius: 50%; background: #ff4e45; box-shadow: 0 0 0 4px #1a1a1aaa; }"),
    ("  .metro-page-dots i.is-active { background: #e1d080; }",
     "  .metro-page-dots i.is-active { background: #ff4e45; }"),
    ("  .metro-more { color: #d5ccad; }",
     "  .metro-more { color: #f1f1f1; }"),
    ("  .metro-mobile-actions { gap: 2px; }",
     "  .metro-mobile-actions { gap: 4px; margin-left: auto; padding-right: 2px; }"),
    ("  .metro-mobile-header { min-height: 55px; margin: 1px -3px 8px; }",
     "  .metro-mobile-header { min-height: 56px; margin: 2px 0 10px; padding: 0 2px; gap: 10px; }"),
    ("  .sonic-mobile-player .sonic-player-info span { color: #c0b99f; font-size: 11px; }",
     "  .sonic-mobile-player .sonic-player-info span { color: #aaaaaa; font-size: 11px; }"),
    ("  .sonic-mobile-player .sonic-player-info strong { color: #eee6cf; font-size: 14px; font-weight: 550; }",
     "  .sonic-mobile-player .sonic-player-info strong { color: #f1f1f1; font-size: 14px; font-weight: 550; }"),
]
missing = []
for old,new in repls:
    if old in s:
        s=s.replace(old,new)
    else:
        missing.append(old[:80])
p.write_text(s, encoding='utf-8')
print('ok missing=', len(missing))
for m in missing[:10]:
    print('MISS', m)
