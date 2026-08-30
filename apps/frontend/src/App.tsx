import { BrowserRouter, Navigate, Route, Routes, useParams } from 'react-router-dom'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { AppShell } from './components/layout/AppShell'
import { OwnerProvider } from './context/OwnerContext'
import { PlanDetailPage } from './pages/PlanDetailPage'
import { PlanListPage } from './pages/PlanListPage'
import { SharedPlanPage } from './pages/SharedPlanPage'

const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      staleTime: 10_000,
      refetchOnWindowFocus: false,
      retry: 1,
    },
  },
})

export default function App() {
  return (
    <QueryClientProvider client={queryClient}>
      <OwnerProvider>
        <BrowserRouter>
          <Routes>
            <Route element={<AppShell />}>
              <Route index element={<PlanListPage />} />
              <Route path="plans/:planId" element={<PlanDetailPage />} />
              <Route path="import" element={<SharedPlanPage />} />
              <Route path="s/:shareToken" element={<SharedPlanPage />} />
              <Route path="shared" element={<Navigate to="/import" replace />} />
              <Route path="shared/:shareToken" element={<SharedTokenRedirect />} />
              <Route path="plans" element={<Navigate to="/" replace />} />
              <Route path="*" element={<Navigate to="/" replace />} />
            </Route>
          </Routes>
        </BrowserRouter>
      </OwnerProvider>
    </QueryClientProvider>
  )
}

function SharedTokenRedirect() {
  const { shareToken } = useParams()
  if (!shareToken) return <Navigate to="/import" replace />
  return <Navigate to={`/s/${encodeURIComponent(shareToken)}`} replace />
}
