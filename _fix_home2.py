from pathlib import Path
p = Path(r"C:\Projects\SoftyFy\frontend\src\pages\Home.tsx")
s = p.read_text(encoding="utf-8", errors="replace")

old = """              {heroSongs.map((song) => {
                const isCurrent = currentSong?.id === song.id
                const playing = isCurrent && status === 'playing'
                return (
                  <motion.button key={`hero-${song.id}`} type="button" className="metro-quick-item" variants={cardReveal} whileTap={{ scale: 0.97 }} onClick={() => playSong(song, heroSongs)}>
                    <Cover src={song.coverSrc} alt="" className="metro-quick-cover" width={200} />
                    <span className="metro-quick-overlay metro-quick-copy">
                      <strong>{song.title}</strong>
                      <span>{song.artist}</span>
                    </span>
                    {playing ? (
                      <span className="metro-playing-bars" aria-hidden="true"><i /><i /><i /></span>
                    ) : (
                      <span className="metro-quick-play" aria-hidden="true"><PlayIcon /></span>
                    )}
                  </motion.button>
                )
              })}"""
new = """              {heroSongs.map((song) => {
                const isCurrent = currentSong?.id === song.id
                const playing = isCurrent && status === 'playing'
                const loading = isCurrent && status === 'loading'
                return (
                  <motion.button key={`hero-${song.id}`} type="button" className={`metro-quick-item${isCurrent ? ' is-current' : ''}${loading ? ' is-loading' : ''}`} variants={cardReveal} whileTap={{ scale: 0.97 }} onClick={() => playSong(song, heroSongs)} aria-busy={loading}>
                    <Cover src={song.coverSrc} alt="" className="metro-quick-cover" width={200} />
                    <span className="metro-quick-overlay metro-quick-copy">
                      <strong>{song.title}</strong>
                      <span>{song.artist}</span>
                    </span>
                    {loading ? (
                      <span className="metro-card-loading" aria-label="Loading"><span className="metro-card-spinner" /></span></span>
                    ) : playing ? (
                      <span className="metro-playing-bars" aria-hidden="true"><i /><i /><i /></span>
                    ) : (
                      <span className="metro-quick-play" aria-hidden="true"><PlayIcon /></span>
                    )}
                  </motion.button>
                )
              })}"""
# try exact
if old in s:
    s = s.replace(old, new)
    print('ok exact')
else:
    # fallback: line-based replace
    lines = s.splitlines()
    out=[]
    i=0
    replaced=False
    while i < len(lines):
        if "const playing = isCurrent && status === 'playing'" in lines[i] and not replaced and i>150 and i<190:
            # replace block from i-1? 
            # find start of map item
            # We'll reconstruct
            indent = '              '
            block = [
"                const isCurrent = currentSong?.id === song.id",
"                const playing = isCurrent && status === 'playing'",
"                const loading = isCurrent && status === 'loading'",
"                return (",
"                  <motion.button key={`hero-${song.id}`} type=\"button\" className={`metro-quick-item${isCurrent ? ' is-current' : ''}${loading ? ' is-loading' : ''}`} variants={cardReveal} whileTap={{ scale: 0.97 }} onClick={() => playSong(song, heroSongs)} aria-busy={loading}>",
"                    <Cover src={song.coverSrc} alt=\"\" className=\"metro-quick-cover\" width={200} />",
"                    <span className=\"metro-quick-overlay metro-quick-copy\">",
"                      <strong>{song.title}</strong>",
"                      <span>{song.artist}</span>",
"                    </span>",
"                    {loading ? (",
"                      <span className=\"metro-card-loading\" aria-label=\"Loading\"><span className=\"metro-card-spinner\" /></span></span>",
"                    ) : playing ? (",
"                      <span className=\"metro-playing-bars\" aria-hidden=\"true\"><i /><i /><i /></span>",
"                    ) : (",
"                      <span className=\"metro-quick-play\" aria-hidden=\"true\"><PlayIcon /></span>",
"                    )}",
"                  </motion.button>",
"                )",
            ]
            # skip old lines until we see closing of this map item: "                )" followed by "              })"
            out.extend(block)
            # advance i past old block
            # old had: playing line, return (, motion.button..., ..., ), (end)
            j=i
            # consume until line that is exactly "                )" and next is "              })"
            while j < len(lines):
                if lines[j].rstrip() == "                )" and j+1 < len(lines) and lines[j+1].rstrip() == "              })":
                    j += 1 # include this )
                    break
                j += 1
            i = j + 1
            replaced=True
            continue
        out.append(lines[i]); i+=1
    s='\n'.join(out) + ('\n' if s.endswith('\n') else '')
    print('ok fallback', replaced)

# shelf cards
old2 = """              <motion.button key={`${section.id}-${song.id}`} type="button" className="metro-song-card" variants={cardReveal} whileTap={{ scale: 0.96 }} onClick={() => playSong(song, section.songs)}>
                <motion.span className="metro-song-card-art" layoutId={`now-playing-art-${song.id}`}>
                  <Cover src={song.coverSrc} alt="" className="metro-song-cover" width={400} />
                  {currentSong?.id === song.id && status === 'playing' && <i className="metro-song-playing" />}
                </motion.span>"""
new2 = """              <motion.button key={`${section.id}-${song.id}`} type="button" className={`metro-song-card${currentSong?.id === song.id ? ' is-current' : ''}${currentSong?.id === song.id && status === 'loading' ? ' is-loading' : ''}`} variants={cardReveal} whileTap={{ scale: 0.96 }} onClick={() => playSong(song, section.songs)} aria-busy={currentSong?.id === song.id && status === 'loading'}>
                <motion.span className="metro-song-card-art" layoutId={`now-playing-art-${song.id}`}>
                  <Cover src={song.coverSrc} alt="" className="metro-song-cover" width={400} />
                  {currentSong?.id === song.id && status === 'loading' && <span className="metro-card-loading metro-card-loading--cover" aria-label="Loading"><span className="metro-card-spinner" /></span></span>}
                  {currentSong?.id === song.id && status === 'playing' && <i className="metro-song-playing" />}
                </motion.span>"""
if old2 in s:
    s=s.replace(old2,new2)
    print('ok shelf')
else:
    # try to at least add loading on shelf via simpler replace
    old3 = "                  {currentSong?.id === song.id && status === 'playing' && <i className=\"metro-song-playing\" />}"
    new3 = """                  {currentSong?.id === song.id && status === 'loading' && <span className=\"metro-card-loading metro-card-loading--cover\" aria-label=\"Loading\"><span className=\"metro-card-spinner\" /></span></span>}
                  {currentSong?.id === song.id && status === 'playing' && <i className=\"metro-song-playing\" />}"""
    if old3 in s:
        s=s.replace(old3,new3)
        print('ok shelf simple')
    else:
        print('shelf not found')
p.write_text(s, encoding='utf-8')
