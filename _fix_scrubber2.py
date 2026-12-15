from pathlib import Path
p = Path(r"C:\Projects\SoftyFy\frontend\src\index.css")
s = p.read_text(encoding='utf-8', errors='replace')
old = "  .sonic-now-play-column .scrubber { background: linear-gradient(to right, #ff4e45 var(--fill,0%), #3a3a3a var(--fill,0%)); }"
if old in s:
    s = s.replace(old, "  .sonic-now-play-column .scrubber { height: 5px; background: linear-gradient(to right, #ff4e45 var(--fill,0%), #3a3a3a var(--fill,0%)); }")
    p.write_text(s, encoding='utf-8')
    print('ok')
else:
    print('not found')
