from pathlib import Path
p = Path(r"C:\Projects\SoftyFy\frontend\src\components\player\NowPlayingSheet.tsx")
s = p.read_text(encoding='utf-8', errors='replace')
old = """                <div className=\"sonic-now-heading\">
                  <span>SoftyFy A� Now playing</span>
                  <button type=\"button\" className=\"sonic-now-close\" onClick={onClose} aria-label=\"Collapse now playing\"><ChevronDownIcon /></button>
                </div>"""
# try by searching the actual chars
import re
m = re.search(r'<div className="sonic-now-heading">.*?</div>', s, re.S)
print(bool(m))
if m:
    s2 = s[:m.start()] + """<div className="sonic-now-heading">
                  <span>SoftyFy · Now playing</span>
                </div>""" + s[m.end():]
    p.write_text(s2, encoding='utf-8')
    print('ok')
