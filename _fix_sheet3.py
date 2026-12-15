from pathlib import Path
p = Path(r"C:\Projects\SoftyFy\frontend\src\index.css")
s = p.read_text(encoding='utf-8', errors='replace')
old = """.metro-playback-sheet-quality { padding-top: 15px; border-top: 1px solid #333333; }"""
new = """.metro-playback-sheet-quality { padding: 14px 0 2px; border-top: 1px solid #333333; border-bottom: 1px solid #333333; }"""
if old not in s:
    print('NOT FOUND'); raise SystemExit(1)
p.write_text(s.replace(old,new), encoding='utf-8')
print('ok')
