from ytmusicapi import YTMusic
import json
yt=YTMusic()
c=yt.get_charts(country='IN')
# show structure
for k,v in c.items():
    if isinstance(v, list):
        print(k, 'len', len(v))
        if v: print(' first keys', list(v[0].keys())[:12])
    elif isinstance(v, dict):
        print(k, 'dict', list(v.keys())[:10])
