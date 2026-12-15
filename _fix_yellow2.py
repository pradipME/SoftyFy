from pathlib import Path
p = Path(r"C:\Projects\SoftyFy\frontend\src\index.css")
s = p.read_text(encoding='utf-8', errors='replace')
repls = {
    "  body { background-color: #121108; }": "  body { background-color: #030303; }",
    "  .sonic-shell { background: #121108; }": "  .sonic-shell { background: #030303; }",
    "  .metro-page-name { margin: 0; color: #e8e2c9; font-size: 26px; font-weight: 450; letter-spacing: -.045em; }":
    "  .metro-page-name { margin: 0; color: #f1f1f1; font-size: 26px; font-weight: 600; letter-spacing: -.04em; }",
    "  .metro-chip { min-height: 36px; padding: 0 15px; border-color: transparent; background: #181818; color: #d6d0b5; font-size: 13px; }":
    "  .metro-chip { min-height: 36px; padding: 0 15px; border-color: transparent; background: #272727; color: #f1f1f1; font-size: 13px; }",
    "  .metro-quick-overlay span { color: #e5e0d3; font-size: 8px; }": "  .metro-quick-overlay span { color: #d6d6d6; font-size: 8px; }",
    "  .metro-page-dots i { width: 8px; height: 8px; border-radius: 50%; background: #746e57; }":
    "  .metro-page-dots i { width: 8px; height: 8px; border-radius: 50%; background: #555; }",
    "  .metro-album-card > strong { color: #eee8d1; font-size: 12px; }": "  .metro-album-card > strong { color: #f1f1f1; font-size: 12px; }",
    "  .metro-album-card > span:last-child { color: #a9a38e; font-size: 10px; }": "  .metro-album-card > span:last-child { color: #aaaaaa; font-size: 10px; }",
    "  .sonic-mobile-link svg { width: 22px; height: 22px; }": "  .sonic-mobile-link svg { width: 22px; height: 22px; flex: none; }",
    "  .metro-nav-icon { display: grid; place-items: center; }": "  .metro-nav-icon { display: grid; place-items: center; width: 24px; height: 24px; }",
}
for a,b in repls.items():
    s=s.replace(a,b)
p.write_text(s, encoding='utf-8')
print('ok')
