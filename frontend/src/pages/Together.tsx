import { useState, type FormEvent } from 'react'
import { Music2Icon, PeopleIcon, ShareIcon } from '../components/ui/icons'
import { useListeningRoom } from '../context/ListeningRoomContext'
import { usePlayer } from '../context/PlayerContext'

export function TogetherPage() {
  const { room, memberId, connected, busy, error, createRoom, joinRoom, leaveRoom, clearError } = useListeningRoom()
  const { currentSong, status } = usePlayer()
  const isHost = room?.hostId === memberId
  const [code, setCode] = useState('')
  const [notice, setNotice] = useState('')

  const submitJoin = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    clearError()
    setNotice('')
    try {
      await joinRoom(code)
      setCode('')
    } catch {
      // The room context exposes a short, user-facing error.
    }
  }

  const onCreateRoom = async () => {
    clearError()
    setNotice('')
    try {
      await createRoom()
    } catch {
      // The room context exposes a short, user-facing error.
    }
  }

  const shareRoom = async () => {
    if (!room) return
    const inviteText = `Join my SoftyFy listening room with code ${room.code}`
    try {
      if (navigator.share) {
        await navigator.share({ title: 'Listen together on SoftyFy', text: inviteText })
        return
      }
      await navigator.clipboard.writeText(inviteText)
      setNotice('Invite copied. Send it to your person.')
    } catch {
      try {
        await navigator.clipboard.writeText(room.code)
        setNotice('Room code copied.')
      } catch {
        setNotice(`Share this room code: ${room.code}`)
      }
    }
  }

  const copyCode = async () => {
    if (!room) return
    try {
      await navigator.clipboard.writeText(room.code)
      setNotice('Room code copied.')
    } catch {
      setNotice(`Your room code is ${room.code}`)
    }
  }

  return (
    <div className="sonic-page sonic-page--compact together-page">
      <header className="together-heading">
        <div className="together-heading-mark"><PeopleIcon /></div>
        <p className="sonic-eyebrow">LISTEN TOGETHER</p>
        <h1 className="sonic-page-title">A room for two.</h1>
        <p className="sonic-page-intro">Press play from either phone and stay in sync, wherever you are.</p>
      </header>

      {room ? (
        <section className="together-room-card" aria-label="Your listening room">
          <div className="together-room-topline">
            <span className={`together-status-dot${connected ? ' is-connected' : ''}`} />
            <span>{connected ? 'ROOM LIVE' : 'RECONNECTING'}</span>
            <span className="together-listener-count">{room.members.length} / 2 listening</span>
          </div>

          <p className="together-room-caption">YOUR ROOM CODE</p>
          <button type="button" className="together-room-code" onClick={() => { void copyCode() }} aria-label={`Copy room code ${room.code}`}>
            {room.code.split('').map((digit, index) => <span key={`${index}-${digit}`}>{digit}</span>)}
          </button>
          <p className="together-room-hint">
            {room.members.length === 2 ? 'You’re both here. Pick a song and listen together.' : 'Share the code and your person can join.'}
          </p>

          <div className="together-now-playing">
            <div className="together-track-art">
              {currentSong?.coverSrc
                ? <img src={currentSong.coverSrc} alt="" />
                : <Music2Icon />}
            </div>
            <div className="together-track-copy">
              <span>{currentSong ? (status === 'playing' ? 'PLAYING IN YOUR ROOM' : 'READY IN YOUR ROOM') : 'ROOM PLAYBACK'}</span>
              <strong>{currentSong?.title ?? 'Choose a song to start'}</strong>
              <small>{currentSong?.artist ?? 'Both listeners will hear it together'}</small>
            </div>
            {status === 'playing' && <span className="together-equalizer" aria-label="Playing"><i /><i /><i /></span>}
          </div>

          <div className="together-room-actions">
            <button type="button" className="together-primary-button" onClick={() => { void shareRoom() }}>
              <ShareIcon /> <span>Share invite</span>
            </button>
            <button
              type="button"
              className="together-secondary-button"
              onClick={() => { void leaveRoom() }}
              disabled={busy}
              aria-label={isHost ? 'End room for everyone' : 'Leave room'}
            >
              {isHost ? 'End room' : 'Leave room'}
            </button>
          </div>
        </section>
      ) : (
        <div className="together-entry-grid">
          <section className="together-entry-card together-create-card">
            <span className="together-card-icon"><PeopleIcon /></span>
            <p className="together-card-kicker">START A ROOM</p>
            <h2>Make it a shared listen.</h2>
            <p>Create a private room for two. We’ll make a five-digit code to send to your person.</p>
            <button type="button" className="together-primary-button" onClick={() => { void onCreateRoom() }} disabled={busy}>
              <PeopleIcon /> <span>{busy ? 'Creating room…' : 'Create a room'}</span>
            </button>
          </section>

          <section className="together-entry-card">
            <span className="together-card-icon together-card-icon--soft"><Music2Icon /></span>
            <p className="together-card-kicker">JOIN YOUR PERSON</p>
            <h2>Have a room code?</h2>
            <p>Enter the five digits they shared with you.</p>
            <form className="together-join-form" onSubmit={(event) => { void submitJoin(event) }}>
              <label className="sr-only" htmlFor="together-room-code">Five-digit room code</label>
              <input
                id="together-room-code"
                type="text"
                inputMode="numeric"
                autoComplete="one-time-code"
                pattern="[0-9]{5}"
                maxLength={5}
                value={code}
                onChange={(event) => { setCode(event.target.value.replace(/\D/g, '').slice(0, 5)); clearError() }}
                placeholder="12345"
                aria-describedby={error ? 'together-error' : undefined}
              />
              <button type="submit" className="together-secondary-button" disabled={busy || code.length !== 5}>
                {busy ? 'Joining…' : 'Join room'}
              </button>
            </form>
          </section>
        </div>
      )}

      {error && <p className="together-message is-error" id="together-error" role="alert">{error}</p>}
      {notice && <p className="together-message" role="status">{notice}</p>}

      <div className="together-footnote">
        <span className="together-footnote-line" />
        <span>Two phones. One queue. One moment.</span>
        <span className="together-footnote-line" />
      </div>
    </div>
  )
}
