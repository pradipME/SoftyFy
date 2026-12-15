from pathlib import Path
p = Path(r"C:\Projects\SoftyFy\frontend\src\index.css")
s = p.read_text(encoding='utf-8', errors='replace')
old = """  .sonic-search-box { background: #1a1a1a; border-color: #333; }
  .sonic-search-input { color: #f1f1f1; }
  .sonic-search-input::placeholder { color: #777; }"""
new = """  .sonic-search-box { background: #1a1a1a; border-color: #333; }
  .sonic-search-box > svg { color: #ff4e45; }
  .sonic-search-box:focus-within { border-color: #ff4e45; }
  .sonic-search-input { color: #f1f1f1; }
  .sonic-search-input::placeholder { color: #777; }
  .sonic-search-clear { color: #aaaaaa; }"""
if old not in s:
    print('NOT FOUND'); raise SystemExit(1)
p.write_text(s.replace(old,new), encoding='utf-8')
print('ok')
