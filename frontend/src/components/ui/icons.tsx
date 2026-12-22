import type { ReactNode, SVGProps } from 'react'

function icon(paths: ReactNode) {
  return function Icon(props: SVGProps<SVGSVGElement>) {
    return (
      <svg
        viewBox="0 0 24 24"
        fill="none"
        stroke="currentColor"
        strokeWidth={1.8}
        strokeLinecap="round"
        strokeLinejoin="round"
        aria-hidden="true"
        {...props}
      >
        {paths}
      </svg>
    )
  }
}

export const HomeIcon = icon(
  <>
    <path d="M3 10.5 12 3l9 7.5" />
    <path d="M5 9.5V21h14V9.5" />
    <path d="M9.5 21v-6h5v6" />
  </>,
)

export const MusicIcon = icon(
  <>
    <path d="M9 18V5l12-2v13" />
    <circle cx="6" cy="18" r="3" />
    <circle cx="18" cy="16" r="3" />
  </>,
)

export const ListMusicIcon = icon(
  <>
    <path d="M3 6h11" />
    <path d="M3 12h11" />
    <path d="M3 18h6" />
    <path d="M17 5v11" />
    <circle cx="15" cy="18" r="2.5" />
  </>,
)

export const SearchIcon = icon(
  <>
    <circle cx="11" cy="11" r="7" />
    <path d="m20 20-3.2-3.2" />
  </>,
)

export const DownloadIcon = icon(
  <>
    <path d="M12 3v12" />
    <path d="m7 10 5 5 5-5" />
    <path d="M5 19h14" />
  </>,
)

export const CloseIcon = icon(
  <>
    <path d="M6 6l12 12" />
    <path d="M18 6 6 18" />
  </>,
)

export const ChevronDownIcon = icon(<path d="m6 10 6 6 6-6" />)
export const ChevronUpIcon = icon(<path d="m6 14 6-6 6 6" />)
export const ArrowLeftIcon = icon(
  <>
    <path d="M19 12H5" />
    <path d="m11 6-6 6 6 6" />
  </>,
)

export const ArrowRightIcon = icon(
  <>
    <path d="M5 12h14" />
    <path d="m13 6 6 6-6 6" />
  </>,
)

export const PlayIcon = icon(<path d="M8 5v14l11-7Z" />)

export const PauseIcon = icon(
  <>
    <path d="M9 5v14" />
    <path d="M15 5v14" />
  </>,
)

export const SkipBackIcon = icon(
  <>
    <path d="M19 20 9 12l10-8v16Z" />
    <path d="M5 4v16" />
  </>,
)

export const SkipForwardIcon = icon(
  <>
    <path d="M5 4v16l10-8L5 4Z" />
    <path d="M19 4v16" />
  </>,
)

export const ShuffleIcon = icon(
  <>
    <path d="M16 3h5v5" />
    <path d="M4 20 21 3" />
    <path d="M21 16v5h-5" />
    <path d="m15 15 6 6" />
    <path d="M4 4l5 5" />
  </>,
)

export const RepeatIcon = icon(
  <>
    <path d="m17 2 4 4-4 4" />
    <path d="M3 11v-1a4 4 0 0 1 4-4h14" />
    <path d="m7 22-4-4 4-4" />
    <path d="M21 13v1a4 4 0 0 1-4 4H3" />
  </>,
)

export const HeartIcon = icon(
  <path d="M20.8 8.8c0 5.5-8.8 11.2-8.8 11.2S3.2 14.3 3.2 8.8A4.7 4.7 0 0 1 12 6.2a4.7 4.7 0 0 1 8.8 2.6Z" />,
)

export const ShareIcon = icon(
  <>
    <path d="M12 16V4" />
    <path d="m7 9 5-5 5 5" />
    <path d="M5 13v6h14v-6" />
  </>,
)

export const QueueIcon = icon(
  <>
    <path d="M4 6h12" /><path d="M4 11h12" /><path d="M4 16h7" />
    <path d="m16 14 5 3-5 3v-6Z" />
  </>,
)

export const MoreIcon = icon(
  <>
    <circle cx="12" cy="5" r="1" /><circle cx="12" cy="12" r="1" /><circle cx="12" cy="19" r="1" />
  </>,
)

export const HistoryIcon = icon(
  <>
    <path d="M3 12a9 9 0 1 0 2.6-6.4L3 8" /><path d="M3 3v5h5" /><path d="M12 7v5l3 2" />
  </>,
)

export const TrendingIcon = icon(
  <>
    <path d="M4 17 10 11l4 4 6-8" /><path d="M14 7h6v6" />
  </>,
)

export const PeopleIcon = icon(
  <>
    <circle cx="9" cy="8" r="3" /><path d="M3 20v-1a6 6 0 0 1 12 0v1Z" /><path d="M16 5.5a3 3 0 0 1 0 5.8M18 14a5 5 0 0 1 3 4.6V20" />
  </>,
)

export const UserIcon = icon(
  <>
    <circle cx="12" cy="8" r="3.5" /><path d="M4.5 21a7.5 7.5 0 0 1 15 0" />
  </>,
)

export const VolumeIcon = icon(
  <>
    <path d="M11 5 6 9H2v6h4l5 4V5Z" />
    <path d="M15.5 8.5a5 5 0 0 1 0 7" />
    <path d="M18.5 5.5a9 9 0 0 1 0 13" />
  </>,
)

export const VolumeMuteIcon = icon(
  <>
    <path d="M11 5 6 9H2v6h4l5 4V5Z" />
    <path d="m22 9-6 6" />
    <path d="m16 9 6 6" />
  </>,
)

export const LoaderIcon = icon(
  <>
    <path d="M12 3a9 9 0 1 0 9 9" />
  </>,
)

export const Music2Icon = icon(
  <>
    <circle cx="5.5" cy="17.5" r="2.5" />
    <circle cx="17.5" cy="15.5" r="2.5" />
    <path d="M8 17.5V5l12-2.5v12.5" />
  </>,
)

export const ExternalLinkIcon = icon(
  <>
    <path d="M15 3h6v6" />
    <path d="M10 14 21 3" />
    <path d="M18 13v6a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h6" />
  </>,
)

// Music service icons
export const ChartIcon = icon(
  <>
    <path d="M3 3v18h18" />
    <path d="m19 9-5 5-4-4-3 3" />
  </>,
)

export const TrendingUpIcon = icon(
  <>
    <path d="M4 17 10 11l4 4 6-8" />
    <path d="M14 7h6v6" />
  </>,
)

export const FireIcon = icon(
  <>
    <path d="M8.5 14.5A2.5 2.5 0 0 0 11 12c0-1.38-.5-2-1-3-1.072-2.143-.224-4.054 2-6 .5 2.5 2 4.9 4 6.5 2 1.6 3 3.5 3.5 5.5a7 7 0 1 1-14 0c0-1.153.433-2.294 1-3a2.5 2.5 0 0 0 2.5 2.5z" />
  </>,
)

export const NewReleasesIcon = icon(
  <>
    <path d="M12 8V2" />
    <path d="M16 6H8" />
    <path d="M20 4v16a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2h16a2 2 0 0 1 2 2z" />
  </>,
)

export const CategoryIcon = icon(
  <>
    <path d="M4 19.5A2.5 2.5 0 0 1 6.5 17H20" />
    <path d="M6.5 2H20v20H6.5A2.5 2.5 0 0 1 4 19.5v-15A2.5 2.5 0 0 1 6.5 2z" />
  </>,
)

export const ArtistIcon = icon(
  <>
    <circle cx="12" cy="8" r="3.5" />
    <path d="M4.5 21a7.5 7.5 0 0 1 15 0" />
    <path d="M8.5 15.5 15.5 8.5" />
  </>,
)

export const AlbumIcon = icon(
  <>
    <rect x="2" y="4" width="20" height="16" rx="2" />
    <path d="M8 12h8" />
    <path d="M12 8v8" />
  </>,
)

export const RelatedIcon = icon(
  <>
    <circle cx="18" cy="6" r="3" />
    <circle cx="6" cy="18" r="3" />
    <path d="M13.5 9.5 16.5 12.5" />
    <path d="M17 9.5 20 12.5" />
    <path d="M3.5 14.5 6.5 17.5" />
    <path d="M7 14.5 10 17.5" />
  </>,
)

export const CalendarIcon = icon(
  <>
    <rect x="3" y="4" width="18" height="18" rx="2" ry="2" />
    <path d="M16 2v4" />
    <path d="M8 2v4" />
    <path d="M3 10h18" />
  </>,
)

export const ClockIcon = icon(
  <>
    <circle cx="12" cy="12" r="10" />
    <path d="M12 6v6l4 2" />
  </>,
)
