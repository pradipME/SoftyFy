from pathlib import Path
p = Path(r"C:\Projects\SoftyFy\frontend\src\pages\Home.tsx")
s = p.read_text(encoding="utf-8")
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
# normalize line endings for matching
s2 = s.replace('\r\n','\n')
old2 = old.replace('\r\n','\n')
new2 = new.replace('\r\n','\n')
if old2 not in s2:
    print('NOTFOUND')
    # find by first line
    first = "              {heroSongs.map((song) => {"
    print(first in s2)
    idx=s2.find(first)
    print(idx)
    print(s2[idx:idx+80].encode('unicode_escape'))
    raise SystemExit(1)
s2 = s2.replace(old2, new2)
p.write_text(s2.replace('\n','\r\n'), encoding='utf-8')
print('ok')
