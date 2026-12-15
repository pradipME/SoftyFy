from ytmusicapi import YTMusic
import json
yt = YTMusic()
cats = yt.get_mood_categories()
print(type(cats).__name__)
if isinstance(cats, dict):
    print("keys:", list(cats.keys())[:5])
    for k,v in list(cats.items())[:1]:
        print("section", k, "type", type(v).__name__)
        if isinstance(v, list) and v:
            print("first keys:", list(v[0].keys()))
            print("first:", json.dumps(v[0], ensure_ascii=False)[:500])
elif isinstance(cats, list) and cats:
    print("first keys:", list(cats[0].keys()))
