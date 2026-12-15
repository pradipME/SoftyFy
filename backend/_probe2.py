from ytmusicapi import YTMusic
yt=YTMusic()
cats=yt.get_mood_categories()
# flatten
items=[]
for section, lst in cats.items():
    for c in lst[:3]:
        items.append({"section":section, **c})
for item in items[:5]:
    print(item)
