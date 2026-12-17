import { Link } from 'react-router-dom'
import { useListeningRoom } from '../../context/ListeningRoomContext'
import { ArrowRightIcon, PeopleIcon } from '../ui/icons'

type RoomLiveIndicatorProps = { variant: 'home' | 'player' | 'mini' }

/** A live room shortcut that stays visible in the home and playback surfaces. */
export function RoomLiveIndicator({ variant }: RoomLiveIndicatorProps) {
  const { room, connected } = useListeningRoom()
  if (!room) return null

  const stateClass = connected ? 'is-live' : 'is-reconnecting'
  const stateLabel = connected ? 'LIVE' : 'SYNCING'
  const listenerCount = `${room.members.length}/2`
  const description = connected
    ? `Room live, ${room.members.length} of 2 listeners. Open room details.`
    : 'Reconnecting to your listening room. Open room details.'

  if (variant === 'home') {
    return (
      <Link to="/together" className={`room-live-indicator room-live-indicator--home ${stateClass}`} aria-label={description}>
        <span className="room-live-home-icon"><PeopleIcon /></span>
        <span className="room-live-home-copy">
          <strong>{connected ? 'Your room is live' : 'Reconnecting to your room'}</strong>
          <small>{connected ? `${room.members.length} listening · room ${room.code}` : 'Trying to reconnect…'}</small>
        </span>
        <ArrowRightIcon className="room-live-home-arrow" />
      </Link>
    )
  }

  if (variant === 'mini') {
    return (
      <span className={`room-live-indicator room-live-indicator--mini ${stateClass}`} role="status" aria-label={description}>
        <i className="room-live-dot" aria-hidden="true" />
        <b>{stateLabel}</b>
        <small>{listenerCount}</small>
      </span>
    )
  }

  return (
    <Link
      to="/together"
      className={`room-live-indicator room-live-indicator--${variant} ${stateClass}`}
      aria-label={description}
      title={description}
    >
      <i className="room-live-dot" aria-hidden="true" />
      <b>{connected ? 'ROOM LIVE' : 'SYNCING'}</b>
      <small>{listenerCount}</small>
    </Link>
  )
}
