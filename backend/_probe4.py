from ytmusicapi import YTMusic
import json
yt=YTMusic()
# mood playlists shape
cats=yt.get_mood_categories()
first = list(cats.values())[0][0]
print(first)
pls = yt.get_mood_playlists(first["params"])
print(type(pls), len(pls))
if pls:
    print(list(pls[0].keys()))
    print(json.dumps(pls[0], ensure_ascii=False)[:500])
