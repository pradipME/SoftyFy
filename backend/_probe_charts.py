from ytmusicapi import YTMusic
import json
yt=YTMusic()
try:
    charts=yt.get_charts(country='IN')
    print(type(charts).__name__)
    if isinstance(charts, dict):
        for k,v in charts.items():
            if isinstance(v, dict):
                print(k, 'dict keys', list(v.keys())[:8])
                items=v.get('items')
                if isinstance(items,list):
                    print('  items len', len(items))
                    if items: print('  first keys', list(items[0].keys())[:10])
            elif isinstance(v, list):
                print(k, 'list len', len(v))
except Exception as e:
    print('ERR', e)
