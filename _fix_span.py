from pathlib import Path
p = Path(r"C:\Projects\SoftyFy\frontend\src\pages\Home.tsx")
s = p.read_text(encoding='utf-8')
old = '''                    {loading ? (
                      <span className="metro-card-loading" aria-label="Loading"><span className="metro-card-spinner" /></span></span>
                    ) : playing ? ('''
new = '''                    {loading ? (
                      <span className="metro-card-loading" aria-label="Loading"><span className="metro-card-spinner" /></span>
                    ) : playing ? ('''
if old not in s:
    print('NOT FOUND')
    # debug
    idx = s.find('metro-card-loading')
    print(repr(s[idx:idx+120]))
    raise SystemExit(1)
p.write_text(s.replace(old,new), encoding='utf-8')
print('ok')
