from pathlib import Path
p = Path(r"C:\Projects\SoftyFy\frontend\src\index.css")
s = p.read_text(encoding='utf-8', errors='replace')
repls = [
    ("  :root { --metro-accent: #ff4e45; --metro-surface: #1a1a1a; --metro-surface-2: #242424; --metro-muted: #aaaaaa; --color-accent: #ff4e45; --color-accent-strong: #ff6a62; --color-accent-soft: #ff8a84; }",
     "  :root { --metro-accent: #ff4e45; --metro-surface: #1a1a1a; --metro-surface-2: #242424; --metro-muted: #aaaaaa; --color-accent: #ff4e45; --color-accent-strong: #ff6a62; --color-accent-soft: #ff8a84; --sn-chartreuse: #ff4e45; }"),
    ("""  :root {
    --metro-accent: #ff4e45;
    --metro-surface: #1a1a1a;
    --metro-surface-2: #242424;
    --metro-muted: #aaaaaa;
    --color-accent: #ff4e45;
    --color-accent-strong: #ff6a62;
    --color-accent-soft: #ff8a84;
  }""",
     """  :root {
    --metro-accent: #ff4e45;
    --metro-surface: #1a1a1a;
    --metro-surface-2: #242424;
    --metro-muted: #aaaaaa;
    --color-accent: #ff4e45;
    --color-accent-strong: #ff6a62;
    --color-accent-soft: #ff8a84;
    --sn-chartreuse: #ff4e45;
  }"""),
]
for old,new in repls:
    if old in s:
        s=s.replace(old,new)
        print('replaced')
    else:
        print('NOT FOUND')
p.write_text(s, encoding='utf-8')
