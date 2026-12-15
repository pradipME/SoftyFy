from pathlib import Path
p = Path(r"C:\Projects\SoftyFy\frontend\src\index.css")
s = p.read_text(encoding='utf-8', errors='replace')
old = "  .metro-nav-indicator { background: #2a1515; }"
new = "  .metro-nav-indicator { background: #2a1515; left: 0; right: 0; margin-inline: auto; transform: none !important; }"
if old in s:
    p.write_text(s.replace(old,new), encoding='utf-8')
    print('ok')
else:
    print('not found')
