from pathlib import Path
p = Path(r"C:\Projects\SoftyFy\frontend\src\index.css")
s = p.read_text(encoding='utf-8', errors='replace')
old = """.scrubber {
  -webkit-appearance: none;
  appearance: none;
  height: 4px;
  border-radius: 9999px;
  background: linear-gradient(
    to right,
    var(--color-accent) 0%,
    var(--color-accent) var(--fill, 0%),
    rgba(255,255,255,0.12) var(--fill, 0%),
    rgba(255,255,255,0.12) 100%
  );
  cursor: pointer;
  transition: height 150ms ease;
}

.scrubber:hover {
  height: 5px;
}

.scrubber:disabled {
  cursor: default;
}

.scrubber::-webkit-slider-thumb {
  -webkit-appearance: none;
  appearance: none;
  width: 14px;
  height: 14px;
  border-radius: 9999px;
  background: var(--color-fg);
  box-shadow: 0 0 6px rgba(0,0,0,0.5);
  opacity: 0;
  transition: opacity 120ms ease, transform 120ms ease;
}

.scrubber:hover::-webkit-slider-thumb,
.scrubber:focus-visible::-webkit-slider-thumb {
  opacity: 1;
  transform: scale(1.1);
}

.scrubber::-moz-range-thumb {
  width: 14px;
  height: 14px;
  border: none;
  border-radius: 9999px;
  background: var(--color-fg);
  box-shadow: 0 0 6px rgba(0,0,0,0.5);
  opacity: 0;
  transition: opacity 120ms ease;
}

.scrubber:hover::-moz-range-thumb,
.scrubber:focus-visible::-moz-range-thumb {
  opacity: 1;
}"""
new = """.scrubber {
  -webkit-appearance: none;
  appearance: none;
  height: 4px;
  border-radius: 9999px;
  background: linear-gradient(
    to right,
    #ff4e45 0%,
    #ff4e45 var(--fill, 0%),
    rgba(255,255,255,0.18) var(--fill, 0%),
    rgba(255,255,255,0.18) 100%
  );
  cursor: pointer;
  transition: height 150ms ease;
}

.scrubber:hover {
  height: 5px;
}

.scrubber:disabled {
  cursor: default;
}

.scrubber::-webkit-slider-thumb {
  -webkit-appearance: none;
  appearance: none;
  width: 14px;
  height: 14px;
  border-radius: 9999px;
  background: #ff4e45;
  box-shadow: 0 0 6px rgba(0,0,0,0.5);
  opacity: 0;
  transition: opacity 120ms ease, transform 120ms ease;
}

.scrubber:hover::-webkit-slider-thumb,
.scrubber:focus-visible::-webkit-slider-thumb {
  opacity: 1;
  transform: scale(1.1);
}

.scrubber::-moz-range-thumb {
  width: 14px;
  height: 14px;
  border: none;
  border-radius: 9999px;
  background: #ff4e45;
  box-shadow: 0 0 6px rgba(0,0,0,0.5);
  opacity: 0;
  transition: opacity 120ms ease;
}

.scrubber:hover::-moz-range-thumb,
.scrubber:focus-visible::-moz-range-thumb {
  opacity: 1;
}"""
if old not in s:
    print('NOT FOUND')
    # debug
    import sys
    sys.exit(1)
p.write_text(s.replace(old,new), encoding='utf-8')
print('ok')
