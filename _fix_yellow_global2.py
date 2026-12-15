from pathlib import Path
p = Path(r"C:\Projects\SoftyFy\frontend\src\index.css")
s = p.read_text(encoding='utf-8', errors='replace')
# remove remaining chartreuse/lime rgba and specific yellow remnants
s = s.replace("rgba(216,255,98,.5)", "rgba(255,78,69,.55)")
s = s.replace("rgba(216,255,98,.08)", "rgba(255,78,69,.1)")
s = s.replace("#d8ff62", "#ff4e45")
s = s.replace("#e7ff9a", "#ff6a62")
s = s.replace("#dfff7e", "#ff8a84")
s = s.replace("#c9db84", "#ff7a73")
# mobile search box specific old purple-ish border
s = s.replace("  .sonic-search-box { min-height: 50px; border: 1px solid #3b3941; border-radius: 12px; background: #232227; gap: 12px; padding: 0 14px; }",
"""  .sonic-search-box { min-height: 50px; border: 1px solid #333; border-radius: 12px; background: #1a1a1a; gap: 12px; padding: 0 14px; }
  .sonic-search-box > svg { color: #ff4e45; }
  .sonic-search-box:focus-within { border-color: #ff4e45; }
  .sonic-search-clear { color: #aaaaaa; }""")
p.write_text(s, encoding='utf-8')
print('ok')
