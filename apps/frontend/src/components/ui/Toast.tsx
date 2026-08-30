import { useEffect } from 'react'
import { cn } from '../../lib/cn'

export function Toast({
  message,
  tone = 'success',
  onClose,
}: {
  message: string | null
  tone?: 'success' | 'danger'
  onClose: () => void
}) {
  useEffect(() => {
    if (!message) return
    const id = window.setTimeout(onClose, 2800)
    return () => window.clearTimeout(id)
  }, [message, onClose])

  if (!message) return null

  return (
    <div
      role="status"
      className={cn(
        'fixed bottom-5 left-1/2 z-50 max-w-[min(420px,calc(100vw-2rem))] -translate-x-1/2 rounded-btn border px-4 py-2.5 text-sm font-medium shadow-[var(--shadow-card)]',
        tone === 'success' && 'border-emerald-200 bg-success-soft text-success',
        tone === 'danger' && 'border-red-200 bg-danger-soft text-danger',
      )}
    >
      {message}
    </div>
  )
}
