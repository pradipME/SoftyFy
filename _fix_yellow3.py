from pathlib import Path
p = Path(r"C:\Projects\SoftyFy\frontend\src\index.css")
s = p.read_text(encoding='utf-8', errors='replace')
repls = {
    "    .metro-mini-action:hover { border-color: #827744; background: #2a1a1a; color: #f0dc80; }":
    "    .metro-mini-action:hover { border-color: #ff4e45; background: #3a1a1a; color: #ffffff; }",
    "  .sonic-now-playing { background: #1a190f; backdrop-filter: none; }":
    "  .sonic-now-playing { background: #0a0a0a; backdrop-filter: none; }",
    "  .metro-now-song-actions { display: flex; flex: none; gap: 2px; overflow: hidden; border-radius: 17px; background: #f5f3ec; }":
    "  .metro-now-song-actions { display: flex; flex: none; gap: 2px; overflow: hidden; border-radius: 17px; background: #f1f1f1; }",
    "  .metro-now-song-actions button + button { border-left: 2px solid #c8c5bc; }":
    "  .metro-now-song-actions button + button { border-left: 2px solid #d1d1d1; }",
}
for a,b in repls.items(): s=s.replace(a,b)
p.write_text(s, encoding='utf-8')
print('ok')
