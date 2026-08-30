import { NavLink, Outlet } from 'react-router-dom'
import { GitFork } from 'lucide-react'
import { cn } from '../../lib/cn'

export function AppShell() {
  return (
    <div className="flex min-h-screen flex-col">
      <header className="sticky top-0 z-20 border-b border-border bg-surface/90 backdrop-blur-md">
        <div className="mx-auto flex h-14 max-w-3xl items-center justify-between gap-4 px-4 sm:px-6">
          <NavLink
            to="/"
            className="flex items-center gap-2.5 text-[15px] font-semibold tracking-tight text-text transition-opacity duration-150 hover:opacity-80"
          >
            <span className="inline-flex h-7 w-7 items-center justify-center rounded-lg bg-primary text-white">
              <GitFork className="h-3.5 w-3.5" strokeWidth={2.5} />
            </span>
            Fork
          </NavLink>
          <nav className="flex items-center gap-0.5 text-sm font-medium">
            <NavLink
              to="/"
              end
              className={({ isActive }) =>
                cn(
                  'rounded-btn px-3 py-1.5 transition-colors duration-150',
                  isActive
                    ? 'bg-primary-soft text-primary'
                    : 'text-text-secondary hover:bg-stone-100 hover:text-text',
                )
              }
            >
              내 계획
            </NavLink>
            <NavLink
              to="/import"
              className={({ isActive }) =>
                cn(
                  'rounded-btn px-3 py-1.5 transition-colors duration-150',
                  isActive
                    ? 'bg-primary-soft text-primary'
                    : 'text-text-secondary hover:bg-stone-100 hover:text-text',
                )
              }
            >
              가져오기
            </NavLink>
          </nav>
        </div>
      </header>

      <main className="flex-1">
        <Outlet />
      </main>

      <footer className="border-t border-border bg-bg">
        <div className="mx-auto max-w-3xl px-4 py-5 text-xs text-text-muted sm:px-6">
          여행 계획을 만들고 공유한 뒤, 마음에 드는 일정을 내 계획으로 가져오세요.
        </div>
      </footer>
    </div>
  )
}
