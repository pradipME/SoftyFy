from pathlib import Path
p = Path(r"C:\Projects\SoftyFy\frontend\src\index.css")
s = p.read_text(encoding='utf-8', errors='replace')
old = """  .sonic-bottom-nav { grid-template-columns: repeat(4,1fr); padding: 8px 14px max(env(safe-area-inset-bottom),8px); border-top: 1px solid #ffffff14; background: #0f0f0f; }
  .sonic-mobile-link { min-height: 56px; gap: 5px; color: #aaaaaa; font-size: 11px; padding: 6px 4px; }
  .sonic-mobile-link svg { width: 22px; height: 22px; flex: none; }
  .sonic-mobile-link.is-active { color: #ff4e45; }
  .sonic-mobile-link.is-active span:not(.sr-only) { color: #ff4e45; }
  .sonic-mobile-link { position: relative; isolation: isolate; }
  .metro-nav-indicator { position: absolute; top: 4px; left: 50%; transform: translateX(-50%); z-index: -1; width: 56px; height: 30px; border-radius: 999px; background: #2a1515; }
  .metro-nav-icon { display: grid; place-items: center; width: 24px; height: 24px; }"""
new = """  .sonic-bottom-nav { grid-template-columns: repeat(4,minmax(0,1fr)); gap: 6px; padding: 8px 16px max(env(safe-area-inset-bottom),8px); border-top: 1px solid #ffffff14; background: #0f0f0f; }
  .sonic-mobile-link { min-height: 58px; gap: 6px; color: #aaaaaa; font-size: 11px; padding: 8px 6px; justify-self: stretch; width: 100%; border-radius: 14px; }
  .sonic-mobile-link svg { width: 22px; height: 22px; flex: none; display: block; }
  .sonic-mobile-link.is-active { color: #ff4e45; }
  .sonic-mobile-link.is-active span:not(.sr-only) { color: #ff4e45; }
  .sonic-mobile-link { position: relative; isolation: isolate; display: flex; flex-direction: column; align-items: center; justify-content: center; text-align: center; }
  .metro-nav-indicator { position: absolute; top: 6px; left: 50%; transform: translateX(-50%); z-index: -1; width: 56px; height: 32px; border-radius: 999px; background: #2a1515; }
  .metro-nav-icon { display: grid; place-items: center; width: 24px; height: 24px; margin: 0 auto; }"""
if old not in s:
    print('NOT FOUND')
    raise SystemExit(1)
p.write_text(s.replace(old,new), encoding='utf-8')
print('ok')
