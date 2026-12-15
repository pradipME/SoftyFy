from pathlib import Path
p = Path(r"C:\Projects\SoftyFy\frontend\src\index.css")
s = p.read_text(encoding='utf-8', errors='replace')
old = "  .metro-nav-indicator { position: absolute; top: 6px; left: 50%; transform: translateX(-50%); z-index: 0; width: 56px; height: 32px; border-radius: 999px; background: #2a1515; pointer-events: none; }"
new = "  .metro-nav-indicator { position: absolute; top: 6px; left: 0; right: 0; margin-inline: auto; transform: none !important; z-index: 0; width: 56px; height: 32px; border-radius: 999px; background: #2a1515; pointer-events: none; }"
if old not in s:
    print('NOT FOUND'); raise SystemExit(1)
p.write_text(s.replace(old,new), encoding='utf-8')
print('ok')
