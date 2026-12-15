from pathlib import Path
p = Path(r"C:\Projects\SoftyFy\frontend\src\pages\Home.tsx")
s = p.read_text(encoding='utf-8')
# fix double closing span
s2 = s.replace('className="metro-card-spinner" /></span></span>', 'className="metro-card-spinner" /></span>')
if s2 == s:
    print('no change')
else:
    print('fixed', s.count('className="metro-card-spinner" /></span></span>'))
    p.write_text(s2, encoding='utf-8')
