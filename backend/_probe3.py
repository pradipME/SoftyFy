from ytmusicapi import YTMusic
import json
yt=YTMusic()
try:
    ex=yt.get_explore()
    print(type(ex).__name__)
    if isinstance(ex, dict):
        print("keys:", list(ex.keys()))
        for k,v in ex.items():
            if isinstance(v, dict):
                print(k, "dict keys", list(v.keys())[:5])
            elif isinstance(v, list):
                print(k, "list len", len(v))
                if v: print(" first keys", list(v[0].keys())[:8])
except Exception as e:
    print("ERR", e)
