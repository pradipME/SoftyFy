import { isStreamingQuality, type PersistedPreferences } from '../context/playerReducer'

const PREFS_KEY = 'softyfy:preferences'
const WORKING_SRC_KEY = 'softyfy:workingSources'

/** Returns localStorage when it is available and usable, otherwise null. */
export function safeStorage(): Storage | null {
  try {
    const storage = window.localStorage
    const probe = '__softyfy_probe__'
    storage.setItem(probe, '1')
    storage.removeItem(probe)
    return storage
  } catch {
    return null
  }
}

export function loadPreferences(storage: Storage | null): PersistedPreferences | null {
  if (storage === null) return null
  try {
    const raw = storage.getItem(PREFS_KEY)
    if (!raw) return null
    const parsed = JSON.parse(raw) as Partial<PersistedPreferences>
    if (typeof parsed !== 'object' || parsed === null) return null
    return {
      volume: typeof parsed.volume === 'number' ? parsed.volume : undefined,
      muted: typeof parsed.muted === 'boolean' ? parsed.muted : undefined,
      repeat: parsed.repeat ?? undefined,
      shuffle: typeof parsed.shuffle === 'boolean' ? parsed.shuffle : undefined,
      streamingQuality: isStreamingQuality(parsed.streamingQuality)
        ? parsed.streamingQuality
        : undefined,
    }
  } catch {
    return null
  }
}

export function savePreferences(
  preferences: PersistedPreferences,
  storage: Storage | null,
): void {
  if (storage === null) return
  try {
    storage.setItem(PREFS_KEY, JSON.stringify(preferences))
  } catch {
    // Ignore write failures (private browsing, quota, etc.)
  }
}

/**
 * Songs that stream from flaky external hosts remember the exact URL that
 * actually played, so the next session starts there instead of retrying hosts
 * that failed before. Keyed by song id; stores the winning audio URL.
 */
export function loadWorkingSources(storage: Storage | null): Record<string, string> {
  if (storage === null) return {}
  try {
    const raw = storage.getItem(WORKING_SRC_KEY)
    if (!raw) return {}
    const parsed = JSON.parse(raw) as Record<string, unknown>
    if (typeof parsed !== 'object' || parsed === null) return {}
    const result: Record<string, string> = {}
    for (const [id, value] of Object.entries(parsed)) {
      if (typeof value === 'string' && value.length > 0) result[id] = value
    }
    return result
  } catch {
    return {}
  }
}

export function saveWorkingSource(storage: Storage | null, sources: Record<string, string>): void {
  if (storage === null) return
  try {
    storage.setItem(WORKING_SRC_KEY, JSON.stringify(sources))
  } catch {
    // Ignore write failures (private browsing, quota, etc.)
  }
}
