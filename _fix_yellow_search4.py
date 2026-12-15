from pathlib import Path
p = Path(r"C:\Projects\SoftyFy\frontend\src\index.css")
s = p.read_text(encoding='utf-8', errors='replace')
old = "  .sonic-search-box { min-height: 50px; border: 1px solid #3b3941; border-radius: 12px; background: #232226; }"
new = """  .sonic-search-box { min-height: 50px; border: 1px solid #333; border-radius: 12px; background: #1a1a1a; gap: 12px; padding: 0 14px; }
  .sonic-search-box > svg { color: #ff4e45; }
  .sonic-search-box:focus-within { border-color: #ff4e45; }
  .sonic-search-clear { color: #aaaaaa; }"""
if old in s:
    p.write_text(s.replace(old,new), encoding='utf-8'); print('ok')
else:
    print('NOT FOUND')
