from pathlib import Path
p = Path(r"C:\Projects\SoftyFy\frontend\src\index.css")
s = p.read_text(encoding='utf-8', errors='replace')
repls = [
    ("  --sn-chartreuse: #d8ff62;", "  --sn-chartreuse: #ff4e45;"),
    ("  --color-accent: #d8ff62;", "  --color-accent: #ff4e45;"),
    ("  --color-accent-strong: #e7ff9a;", "  --color-accent-strong: #ff6a62;"),
    ("  --color-accent-soft: #dfff7e;", "  --color-accent-soft: #ff8a84;"),
    ("  color: var(--sn-chartreuse);", "  color: var(--sn-chartreuse);"), # noop
]
for old,new in repls:
    if old in s:
        s=s.replace(old,new)
        print('ok')
    else:
        print('miss')
p.write_text(s, encoding='utf-8')
