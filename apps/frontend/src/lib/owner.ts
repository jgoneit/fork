const STORAGE_KEY = 'fork.demoOwnerId'

let volatileOwnerId: string | null = null

function createUuid(): string {
  if (typeof crypto !== 'undefined' && 'randomUUID' in crypto) {
    return crypto.randomUUID()
  }
  return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, (char) => {
    const random = (Math.random() * 16) | 0
    const value = char === 'x' ? random : (random & 0x3) | 0x8
    return value.toString(16)
  })
}

export function getOrCreateOwnerId(): string {
  const storage = browserStorage()
  if (storage) {
    try {
      const existing = storage.getItem(STORAGE_KEY)
      if (existing) {
        volatileOwnerId = existing
        return existing
      }
    } catch {
      // Privacy modes and embedded previews may block Web Storage entirely.
    }
  }

  if (volatileOwnerId) return volatileOwnerId

  const next = createUuid()
  volatileOwnerId = next
  if (storage) {
    try {
      storage.setItem(STORAGE_KEY, next)
    } catch {
      // Keep the generated owner for this page session when persistence is unavailable.
    }
  }
  return next
}

export function setOwnerId(ownerId: string): void {
  const next = ownerId.trim()
  volatileOwnerId = next

  const storage = browserStorage()
  if (!storage) return
  try {
    storage.setItem(STORAGE_KEY, next)
  } catch {
    // The in-memory value still keeps the current session usable.
  }
}

function browserStorage(): Storage | null {
  if (typeof window === 'undefined') return null
  try {
    return window.localStorage
  } catch {
    return null
  }
}
