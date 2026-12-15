from pathlib import Path
p = Path(r"C:\Projects\SoftyFy\frontend\src\index.css")
s = p.read_text(encoding='utf-8', errors='replace')
old = """.metro-sheet-volume { display: flex; align-items: center; gap: 13px; padding: 13px 0; border-top: 1px solid #333333; border-bottom: 1px solid #333333; }"""
new = """.metro-sheet-volume { display: flex; align-items: center; gap: 13px; padding: 14px 0 4px; margin-top: 14px; border-top: 1px solid #333333; }"""
if old not in s:
    print('NOT FOUND'); raise SystemExit(1)
p.write_text(s.replace(old,new), encoding='utf-8')
print('ok')
