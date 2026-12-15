from pathlib import Path
p = Path(r"C:\Projects\SoftyFy\frontend\src\index.css")
s = p.read_text(encoding='utf-8', errors='replace')
s2 = s.replace("grid-template-columns: repeat(4,minmax(0,1fr)); gap: 6px; padding: 8px 16px max(env(safe-area-inset-bottom),8px); border-top: 1px solid #ffffff14; background: #0f0f0f;",
               "grid-template-columns: repeat(3,minmax(0,1fr)); gap: 6px; padding: 8px 16px max(env(safe-area-inset-bottom),8px); border-top: 1px solid #ffffff14; background: #0f0f0f;")
# also fix the earlier duplicate mobile block if present
s2 = s2.replace("grid-template-columns: repeat(4,1fr); padding: 7px 10px max(env(safe-area-inset-bottom),8px); border-top: 1px solid #ffffff0d; background: rgba(16,16,18,.97);",
                "grid-template-columns: repeat(3,minmax(0,1fr)); gap: 6px; padding: 8px 16px max(env(safe-area-inset-bottom),8px); border-top: 1px solid #ffffff14; background: #0f0f0f;")
p.write_text(s2, encoding='utf-8')
print('changed', s!=s2)
