import type { ReactNode } from 'react'
import { cn } from '../../lib/cn'

/** Content shell: mobile-first, desktop max-width ~768px centered. */
export function Page({
  children,
  narrow,
  className,
}: {
  children: ReactNode
  narrow?: boolean
  className?: string
}) {
  return (
    <div
      className={cn(
        'mx-auto w-full px-4 py-6 sm:px-6 sm:py-8',
        narrow ? 'max-w-lg' : 'max-w-3xl', /* 48rem = 768px */
        className,
      )}
    >
      {children}
    </div>
  )
}
