css = r"""

/* Loading state for song cards/quick picks */
.metro-card-loading {
  position: absolute;
  top: 8px;
  right: 8px;
  width: 28px;
  height: 28px;
  display: grid;
  place-items: center;
  border-radius: 50%;
  background: rgba(0,0,0,.55);
  backdrop-filter: blur(4px);
  z-index: 2;
}
.metro-card-spinner {
  width: 16px;
  height: 16px;
  border: 2px solid rgba(255,255,255,.25);
  border-top-color: #ff4e45;
  border-radius: 50%;
  animation: metro-spin .8s linear infinite;
}
.metro-song-card.is-loading .metro-song-cover,
.metro-quick-item.is-loading .metro-quick-cover { filter: brightness(.55); }
.metro-quick-item .metro-card-loading { top: 6px; right: 6px; width: 24px; height: 24px; }
.metro-quick-item .metro-card-spinner { width: 14px; height: 14px; }
.metro-song-card-art { position: relative; display: block; }
@keyframes metro-spin { to { transform: rotate(360deg); } }
"""
from pathlib import Path
p = Path(r"C:\Projects\SoftyFy\frontend\src\index.css")
p.write_text(p.read_text(encoding='utf-8') + css, encoding='utf-8')
print('ok')
