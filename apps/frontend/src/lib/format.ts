export function formatDate(value: string): string {
  if (!value) return '—'
  try {
    const date = new Date(`${value}T00:00:00`)
    if (Number.isNaN(date.getTime())) return value
    return new Intl.DateTimeFormat('ko-KR', {
      year: 'numeric',
      month: 'short',
      day: 'numeric',
      weekday: 'short',
    }).format(date)
  } catch {
    return value
  }
}

export function formatTime(value: string | null | undefined): string {
  if (!value) return '시간 미정'
  return value.slice(0, 5)
}

export function formatDateTime(value: string): string {
  try {
    return new Intl.DateTimeFormat('ko-KR', {
      dateStyle: 'medium',
      timeStyle: 'short',
    }).format(new Date(value))
  } catch {
    return value
  }
}

export function defaultStartDate(offsetDays = 14): string {
  const date = new Date()
  date.setDate(date.getDate() + offsetDays)
  const y = date.getFullYear()
  const m = String(date.getMonth() + 1).padStart(2, '0')
  const d = String(date.getDate()).padStart(2, '0')
  return `${y}-${m}-${d}`
}

/** Dates exposed by the browser UI; the backend API intentionally supports a wider range. */
export function isSupportedUiDate(value: string): boolean {
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(value)
  if (!match) return false
  const year = Number(match[1])
  const month = Number(match[2])
  const day = Number(match[3])
  if (year < 1900 || year > 9999) return false

  const date = new Date(Date.UTC(year, month - 1, day))
  return (
    date.getUTCFullYear() === year &&
    date.getUTCMonth() === month - 1 &&
    date.getUTCDate() === day
  )
}

export function createIdempotencyKey(prefix = 'fork'): string {
  const randomId = globalThis.crypto?.randomUUID?.()
  if (randomId) return `${prefix}-${randomId}`
  return `${prefix}-${Date.now()}-${Math.random().toString(36).slice(2, 10)}`
}

export function sharePath(token: string): string {
  return `/s/${encodeURIComponent(token)}`
}

export function shareUrl(token: string): string {
  if (typeof window === 'undefined') return sharePath(token)
  return `${window.location.origin}${sharePath(token)}`
}

export function extractShareToken(value: string): string {
  const trimmed = value.trim()
  try {
    if (trimmed.includes('/s/')) {
      const url = trimmed.startsWith('http')
        ? new URL(trimmed)
        : new URL(trimmed, window.location.origin)
      const parts = url.pathname.split('/s/')
      return decodeURIComponent(parts[1] ?? trimmed)
    }
  } catch {
    // fall through
  }
  return trimmed
}
