from pathlib import Path
p = Path(r"C:\Projects\SoftyFy\frontend\src\pages\Home.tsx")
s = p.read_text(encoding="utf-8", errors="replace")
old = "                  {currentSong?.id === song.id && status === 'playing' && <i className=\"metro-song-playing\" />}"
if old in s:
    new = """                  {currentSong?.id === song.id && status === 'loading' && <span className="metro-card-loading metro-card-loading--cover" aria-label="Loading"><span className="metro-card-spinner" /></span></span>}
                  {currentSong?.id === song.id && status === 'playing' && <i className="metro-song-playing" />}"""
    p.write_text(s.replace(old,new), encoding='utf-8')
    print('ok')
else:
    # try curly quote variants
    idx = s.find("metro-song-playing")
    print('idx', idx)
    print(repr(s[idx-80:idx+80]))
