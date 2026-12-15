css = r"""

/* Fix Now Playing bottom tool icons (mobile) */
@media (max-width: 767px) {
  .metro-now-tools { display: flex !important; align-items: center; justify-content: space-between; gap: 8px; margin-top: 28px; padding: 0 2px; }
  .metro-now-tools > button {
    width: 46px; height: 46px; min-width: 46px;
    display: grid; place-items: center;
    border: 1px solid #3a3a3a; border-radius: 12px;
    background: #1a1a1a; color: #e6e6e6;
  }
  .metro-now-tools > button:first-child,
  .metro-now-tools > button:nth-child(4) { width: 46px; border-radius: 12px; }
  .metro-now-tools > button svg { width: 22px; height: 22px; display: block; }
  .metro-now-tools > button.is-active { color: #ff4e45; border-color: #ff4e45; background: #241313; }
  .metro-now-tools > .metro-more-button {
    width: 46px; height: 46px; min-width: 46px;
    margin-left: auto;
    border: 0; border-radius: 12px;
    background: #f1f1f1; color: #111;
    justify-self: auto;
  }
}
"""
from pathlib import Path
p = Path('frontend/src/index.css')
p.write_text(p.read_text(encoding='utf-8') + css, encoding='utf-8')
print('ok')
