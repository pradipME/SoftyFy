from pathlib import Path
p = Path(r"C:\Projects\SoftyFy\frontend\src\components\player\NowPlayingSheet.tsx")
s = p.read_text(encoding='utf-8')
s = s.replace("  ChevronDownIcon,\n", "")
p.write_text(s, encoding='utf-8')
print('ok')
