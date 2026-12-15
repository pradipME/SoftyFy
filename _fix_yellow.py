from pathlib import Path
p = Path(r"C:\Projects\SoftyFy\frontend\src\index.css")
s = p.read_text(encoding='utf-8', errors='replace')
# general mobile yellow leftovers
repls = {
    '#d8c777': '#ff4e45',
    '#e1d080': '#ff4e45',
    '#eadb8e': '#ff4e45',
    '#e2d07e': '#ff4e45',
    '#e6d58d': '#ff4e45',
    '#d7c875': '#f1f1f1',
    '#eee3bd0d': '#ffffff14',
    '#c6c0a5': '#f1f1f1',
    '#b4ad92': '#aaaaaa',
    '#3b3823': '#2a1a1a',
    '#201e14': '#0f0f0f',
    '#211f15': '#181818',
    '#29271c': '#242424',
    '#494638': '#3a3a3a',
    '#5c5331': '#444444',
    '#eee8d4': '#f1f1f1',
    '#f0ead6': '#f1f1f1',
    '#eee6cf': '#f1f1f1',
    '#dfd9c4': '#cccccc',
    '#d6cfb7': '#aaaaaa',
    '#c4bea6': '#aaaaaa',
    '#bdb79e': '#aaaaaa',
    '#c9c2a7': '#dddddd',
    '#696653': '#444444',
    '#514d3a': '#333333',
    '#e4d48b': '#ff4e45',
    '#c0b99d': '#aaaaaa',
    '#b9b29a': '#aaaaaa',
    '#c0b99f': '#aaaaaa',
    '#45412f': '#333333',
    '#77725f': '#666666',
    '#3c392b': '#333333',
    '#d8d1b8': '#f1f1f1',
    '#494531': '#3a3a3a',
    '#e4ddc4': '#f1f1f1',
    '#c8c0a4': '#aaaaaa',
    '#251e31': '#111111',
    '#d3d0d8': '#f1f1f1',
    '#bcb9c3': '#bbbbbb',
    '#d7d2dc': '#dddddd',
    '#302a3c': '#2a1a1a',
}
for a,b in repls.items():
    s=s.replace(a,b)
p.write_text(s, encoding='utf-8')
print('ok')
