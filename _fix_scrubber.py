from pathlib import Path
p = Path(r"C:\Projects\SoftyFy\frontend\src\index.css")
s = p.read_text(encoding='utf-8', errors='replace')
old = """.scrubber {
  --fill: 0%;
  -webkit-appearance: none;
  appearance: none;
  height: 4px;
  border-radius: 9999px;
  background: linear-gradient(
    to right,
    var(--color-accent) var(--fill, 0%),
    rgba(255,255,255,0.12) var(--fill, 0%),
    rgba(255,255,255,0.12) 100%
  );
  outline: none;
  cursor: pointer;
}
.scrubber:hover {
  background: linear-gradient(
    to right,
    var(--color-accent-strong) var(--fill, 0%),
    rgba(255,255,255,0.2) var(--fill, 0%),
    rgba(255,255,255,0.2) 100%
  );
}
.scrubber:disabled {
  opacity: 0.35;
  cursor: default;
}
.scrubber::-webkit-slider-thumb {
  -webkit-appearance: none;
  width: 14px;
  height: 14px;
  border-radius: 50%;
  background: var(--color-accent);
  border: 2px solid rgba(0,0,0,0.25);
  box-shadow: 0 1px 4px rgba(0,0,0,0.4);
  transition: transform 120ms ease, background 120ms ease;
}
.scrubber:hover::-webkit-slider-thumb,
.scrubber:focus-visible::-webkit-slider-thumb {
  transform: scale(1.15);
  background: var(--color-accent-strong);
}
.scrubber::-moz-range-thumb {
  width: 14px;
  height: 14px;
  border-radius: 50%;
  background: var(--color-accent);
  border: 2px solid rgba(0,0,0,0.25);
  box-shadow: 0 1px 4px rgba(0,0,0,0.4);
}
.scrubber:hover::-moz-range-thumb,
.scrubber:focus-visible::-moz-range-thumb {
  background: var(--color-accent-strong);
}"""
if old not in s:
    print('NOT FOUND'); raise SystemExit(1)
new = """.scrubber {
  --fill: 0%;
  -webkit-appearance: none;
  appearance: none;
  height: 4px;
  border-radius: 9999px;
  background: linear-gradient(
    to right,
    #ff4e45 var(--fill, 0%),
    rgba(255,255,255,0.18) var(--fill, 0%),
    rgba(255,255,255,0.18) 100%
  );
  outline: none;
  cursor: pointer;
}
.scrubber:hover {
  background: linear-gradient(
    to right,
    #ff6a62 var(--fill, 0%),
    rgba(255,255,255,0.28) var(--fill, 0%),
    rgba(255,255,255,0.28) 100%
  );
}
.scrubber:disabled {
  opacity: 0.35;
  cursor: default;
}
.scrubber::-webkit-slider-thumb {
  -webkit-appearance: none;
  width: 14px;
  height: 14px;
  border-radius: 50%;
  background: #ff4e45;
  border: 2px solid rgba(0,0,0,0.25);
  box-shadow: 0 1px 4px rgba(0,0,0,0.4);
  transition: transform 120ms ease, background 120ms ease;
}
.scrubber:hover::-webkit-slider-thumb,
.scrubber:focus-visible::-webkit-slider-thumb {
  transform: scale(1.15);
  background: #ff6a62;
}
.scrubber::-moz-range-thumb {
  width: 14px;
  height: 14px;
  border-radius: 50%;
  background: #ff4e45;
  border: 2px solid rgba(0,0,0,0.25);
  box-shadow: 0 1px 4px rgba(0,0,0,0.4);
}
.scrubber:hover::-moz-range-thumb,
.scrubber:focus-visible::-moz-range-thumb {
  background: #ff6a62;
}"""
p.write_text(s.replace(old,new), encoding='utf-8')
print('ok')
