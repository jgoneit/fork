import type { ReactNode } from 'react'
import { cn } from '../../lib/cn'

export function EmptyState({
  children,
  className,
}: {
  children: ReactNode
  className?: string
}) {
  return (
    <div
      className={cn(
        'flex flex-col items-center justify-center gap-2 rounded-card border border-dashed border-border bg-surface px-6 py-14 text-center',
        className,
      )}
    >
      {children}
    </div>
  )
}
