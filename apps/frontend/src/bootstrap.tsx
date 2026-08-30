import { Component, StrictMode, type ErrorInfo, type ReactNode } from 'react'
import { createRoot, type Root } from 'react-dom/client'
import App from './App'

type RootErrorBoundaryProps = {
  children: ReactNode
}

type RootErrorBoundaryState = {
  failed: boolean
}

class RootErrorBoundary extends Component<RootErrorBoundaryProps, RootErrorBoundaryState> {
  state: RootErrorBoundaryState = { failed: false }

  static getDerivedStateFromError(): RootErrorBoundaryState {
    return { failed: true }
  }

  componentDidCatch(error: unknown, info: ErrorInfo) {
    console.error('Fork frontend failed to render', error, info.componentStack)
  }

  render() {
    if (this.state.failed) {
      return (
        <main className="mx-auto flex min-h-screen max-w-xl items-center px-6 py-16">
          <section role="alert" className="w-full rounded-card border border-border bg-surface p-6">
            <p className="text-xs font-semibold uppercase tracking-[0.18em] text-primary">Fork</p>
            <h1 className="mt-2 text-xl font-semibold text-text">화면을 불러오지 못했습니다</h1>
            <p className="mt-2 text-sm leading-relaxed text-text-secondary">
              브라우저를 새로고침해 주세요. 문제가 계속되면 서비스 상태를 확인한 뒤 다시
              시도해 주세요.
            </p>
          </section>
        </main>
      )
    }

    return this.props.children
  }
}

export function mountForkApp(rootElement: HTMLElement): Root {
  const root = createRoot(rootElement)
  root.render(
    <StrictMode>
      <RootErrorBoundary>
        <App />
      </RootErrorBoundary>
    </StrictMode>,
  )
  return root
}
