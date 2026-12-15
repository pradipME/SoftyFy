from pathlib import Path
p = Path(r"C:\Projects\SoftyFy\frontend\src\index.css")
s = p.read_text(encoding='utf-8', errors='replace')
old = """.metro-playback-sheet-backdrop { position: fixed; z-index: 60; inset: 0; display: flex; align-items: flex-end; justify-content: center; background: #0008; backdrop-filter: blur(3px); }
.metro-playback-sheet { width: min(100%,560px); max-height: min(70dvh,600px); overflow: auto; padding: 10px 22px calc(20px + env(safe-area-inset-bottom)); border: 1px solid #333333; border-radius: 22px 22px 0 0; background: #181818; box-shadow: 0 -14px 45px #0008; color: #f1f1f1; }"""
new = """.metro-playback-sheet-backdrop { position: fixed; z-index: 60; inset: 0; display: flex; align-items: flex-start; justify-content: center; padding: calc(16px + env(safe-area-inset-top)) 12px calc(16px + env(safe-area-inset-bottom)); background: #0008; backdrop-filter: blur(3px); overflow-y: auto; }
.metro-playback-sheet { width: min(100%,560px); max-height: calc(100dvh - 32px - env(safe-area-inset-top) - env(safe-area-inset-bottom)); overflow: auto; margin: auto 0; padding: 10px 22px calc(20px + env(safe-area-inset-bottom)); border: 1px solid #333333; border-radius: 22px; background: #181818; box-shadow: 0 14px 45px #0008; color: #f1f1f1; }"""
if old not in s:
    print('NOT FOUND')
    raise SystemExit(1)
p.write_text(s.replace(old,new), encoding='utf-8')
print('ok')
