import type { ReactNode } from 'react'
import { X } from 'lucide-react'
import { cn } from '../../lib/cn'

export function Alert({
  children,
  tone = 'danger',
  className,
  onDismiss,
}: {
  children: ReactNode
  tone?: 'danger' | 'info'
  className?: string
  onDismiss?: () => void
}) {
  return (
    <div
      role="alert"
      className={cn(
        'flex items-start justify-between gap-3 rounded-btn border px-3.5 py-2.5 text-sm',
        tone === 'danger' && 'border-red-200 bg-danger-soft text-danger',
        tone === 'info' && 'border-primary-border bg-primary-soft text-primary',
        className,
      )}
    >
      <div className="min-w-0 flex-1 leading-relaxed">{children}</div>
      {onDismiss ? (
        <button
          type="button"
          onClick={onDismiss}
          className="shrink-0 rounded-md p-0.5 opacity-60 transition-opacity hover:opacity-100"
          aria-label="닫기"
        >
          <X className="h-4 w-4" strokeWidth={2} />
        </button>
      ) : null}
    </div>
  )
}
