import { cn } from '../../lib/cn'

export function Skeleton({ className }: { className?: string }) {
  return (
    <div
      className={cn(
        'animate-pulse rounded-lg bg-stone-200/70',
        className,
      )}
      aria-hidden
    />
  )
}

export function PlanListSkeleton() {
  return (
    <div className="flex flex-col gap-3" aria-busy="true" aria-label="불러오는 중">
      {[0, 1, 2].map((i) => (
        <div
          key={i}
          className="rounded-card border border-border bg-surface p-5 shadow-[var(--shadow-card)]"
        >
          <Skeleton className="mb-3 h-5 w-2/5 max-w-[200px]" />
          <Skeleton className="mb-4 h-4 w-1/4 max-w-[120px]" />
          <div className="flex gap-2">
            <Skeleton className="h-6 w-20 rounded-md" />
            <Skeleton className="h-6 w-12 rounded-md" />
          </div>
        </div>
      ))}
    </div>
  )
}

export function PlanDetailSkeleton() {
  return (
    <div className="flex flex-col gap-6" aria-busy="true" aria-label="불러오는 중">
      <div>
        <Skeleton className="mb-3 h-4 w-16" />
        <Skeleton className="mb-3 h-8 w-3/5 max-w-[280px]" />
        <Skeleton className="h-4 w-2/5 max-w-[200px]" />
      </div>
      <div className="flex gap-2">
        <Skeleton className="h-9 w-20 rounded-btn" />
        <Skeleton className="h-9 w-20 rounded-btn" />
        <Skeleton className="h-9 w-20 rounded-btn" />
      </div>
      <div className="rounded-card border border-border bg-surface p-5 shadow-[var(--shadow-card)]">
        <Skeleton className="mb-4 h-5 w-24" />
        <div className="flex flex-col gap-3">
          <Skeleton className="h-16 w-full rounded-xl" />
          <Skeleton className="h-16 w-full rounded-xl" />
        </div>
      </div>
    </div>
  )
}

export function SharedPlanSkeleton() {
  return (
    <div className="flex flex-col gap-4" aria-busy="true" aria-label="불러오는 중">
      <Skeleton className="h-6 w-28 rounded-md" />
      <Skeleton className="h-8 w-3/5 max-w-[260px]" />
      <Skeleton className="h-4 w-2/5 max-w-[180px]" />
      <div className="mt-2 rounded-card border border-border bg-surface overflow-hidden">
        <Skeleton className="h-12 w-full rounded-none" />
        <div className="space-y-3 p-4">
          <Skeleton className="h-14 w-full rounded-xl" />
          <Skeleton className="h-14 w-full rounded-xl" />
        </div>
      </div>
    </div>
  )
}
