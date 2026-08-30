import { useRef, useState, type FormEvent } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { CalendarDays, MapPin, Plus } from 'lucide-react'
import { errorMessage } from '../api/client'
import { createPlan, listMyPlans } from '../api/plans'
import { Page } from '../components/layout/Page'
import { Alert } from '../components/ui/Alert'
import { Badge } from '../components/ui/Badge'
import { Button } from '../components/ui/Button'
import { Card } from '../components/ui/Card'
import { EmptyState } from '../components/ui/EmptyState'
import { Field, Input } from '../components/ui/Input'
import { PlanListSkeleton } from '../components/ui/Skeleton'
import { Toast } from '../components/ui/Toast'
import { useOwner } from '../context/useOwner'
import {
  createIdempotencyKey,
  defaultStartDate,
  formatDate,
  formatDateTime,
  isSupportedUiDate,
} from '../lib/format'

export function PlanListPage() {
  const { ownerId } = useOwner()
  const navigate = useNavigate()
  const queryClient = useQueryClient()

  const [showCreate, setShowCreate] = useState(false)
  const [title, setTitle] = useState('')
  const [destination, setDestination] = useState('')
  const [startDate, setStartDate] = useState(defaultStartDate())
  const [dayCount, setDayCount] = useState(3)
  const [zoneId, setZoneId] = useState('Asia/Seoul')
  const [toast, setToast] = useState<string | null>(null)
  const [formError, setFormError] = useState<string | null>(null)
  const createKeys = useRef(new Map<string, string>())

  const plansQuery = useQuery({
    queryKey: ['plans', ownerId],
    queryFn: () => listMyPlans(ownerId),
  })

  const createMutation = useMutation({
    mutationFn: () => {
      const input = {
        title: title.trim(),
        destination: destination.trim(),
        zoneId: zoneId.trim() || 'Asia/Seoul',
        startDate,
        dayCount,
      }
      const fingerprint = JSON.stringify(input)
      let idempotencyKey = createKeys.current.get(fingerprint)
      if (!idempotencyKey) {
        idempotencyKey = createIdempotencyKey('plan')
        createKeys.current.set(fingerprint, idempotencyKey)
      }
      return createPlan(ownerId, input, idempotencyKey)
    },
    onSuccess: ({ data }) => {
      createKeys.current.clear()
      void queryClient.invalidateQueries({ queryKey: ['plans', ownerId] })
      setToast('여행 계획을 만들었습니다.')
      setShowCreate(false)
      setTitle('')
      setDestination('')
      setFormError(null)
      navigate(`/plans/${data.planId}`)
    },
    onError: (err) => setFormError(errorMessage(err)),
  })

  function handleCreate(event: FormEvent) {
    event.preventDefault()
    setFormError(null)
    if (!isSupportedUiDate(startDate)) {
      setFormError('웹 화면에서는 1900년부터 9999년 사이의 올바른 날짜를 입력하세요.')
      return
    }
    createMutation.mutate()
  }

  const plans = plansQuery.data ?? []
  const busy = createMutation.isPending

  return (
    <Page>
      <div className="mb-8 flex flex-wrap items-end justify-between gap-4">
        <div className="max-w-md">
          <h1 className="text-2xl font-semibold tracking-tight text-text sm:text-[1.75rem]">
            내 계획
          </h1>
          <p className="mt-2 text-sm leading-relaxed text-text-secondary">
            일정을 만들고 공유하거나, 다른 사람의 일정을 내 계획으로 가져올 수 있습니다.
          </p>
        </div>
        <Button type="button" onClick={() => setShowCreate(true)}>
          <Plus className="h-4 w-4" strokeWidth={2} />
          새 계획
        </Button>
      </div>

      {plansQuery.isError && (
        <Alert className="mb-4" onDismiss={() => void plansQuery.refetch()}>
          {errorMessage(plansQuery.error)}
        </Alert>
      )}

      {plansQuery.isLoading ? (
        <PlanListSkeleton />
      ) : plans.length === 0 ? (
        <EmptyState>
          <p className="text-sm font-medium text-text">아직 만든 계획이 없습니다</p>
          <p className="max-w-xs text-sm text-text-secondary">
            첫 여행 계획을 만들면 여기에서 이어서 편집할 수 있습니다.
          </p>
          <Button type="button" className="mt-2" onClick={() => setShowCreate(true)}>
            <Plus className="h-4 w-4" strokeWidth={2} />
            첫 계획 만들기
          </Button>
        </EmptyState>
      ) : (
        <ul className="flex flex-col gap-3">
          {plans.map((plan) => (
            <li key={plan.planId}>
              <Link
                to={`/plans/${plan.planId}`}
                className="block rounded-card border border-border bg-surface p-5 shadow-[var(--shadow-card)] transition-colors duration-150 hover:border-border-strong hover:bg-stone-50/40"
              >
                <div className="flex flex-wrap items-start justify-between gap-3">
                  <div className="min-w-0">
                    <h2 className="text-base font-semibold tracking-tight text-text sm:text-lg">
                      {plan.title}
                    </h2>
                    <p className="mt-1 flex items-center gap-1.5 text-sm text-text-secondary">
                      <MapPin className="h-3.5 w-3.5 shrink-0" strokeWidth={2} />
                      {plan.destination}
                    </p>
                  </div>
                  <div className="flex flex-wrap gap-1.5">
                    {plan.forked && <Badge tone="primary">가져온 계획</Badge>}
                  </div>
                </div>
                <div className="mt-4 flex flex-wrap items-center gap-3 text-xs font-medium text-text-secondary">
                  <span className="inline-flex items-center gap-1.5">
                    <CalendarDays className="h-3.5 w-3.5" strokeWidth={2} />
                    {formatDate(plan.startDate)}
                  </span>
                  <span className="text-text-muted">·</span>
                  <span>{plan.dayCount}일</span>
                  <span className="text-text-muted">·</span>
                  <span className="font-normal text-text-muted">
                    {formatDateTime(plan.updatedAt)}
                  </span>
                </div>
              </Link>
            </li>
          ))}
        </ul>
      )}

      {showCreate && (
        <div
          className="fixed inset-0 z-40 grid place-items-center bg-stone-900/25 p-4 backdrop-blur-[2px]"
          role="presentation"
          onClick={(e) => {
            if (e.target === e.currentTarget && plans.length > 0 && !busy) {
              setShowCreate(false)
            }
          }}
        >
          <Card
            className="w-full max-w-md max-h-[90vh] overflow-auto p-6"
            role="dialog"
            aria-modal="true"
            aria-labelledby="create-plan-title"
          >
            <form onSubmit={handleCreate}>
              <fieldset disabled={busy} className="m-0 flex min-w-0 flex-col gap-4 border-0 p-0">
              <div>
                <h2 id="create-plan-title" className="text-lg font-semibold tracking-tight">
                  새 계획 만들기
                </h2>
                <p className="mt-1 text-sm text-text-secondary">
                  기본 정보만 입력하면 일차별 빈 일정이 준비됩니다.
                </p>
              </div>

              {formError && (
                <Alert onDismiss={() => setFormError(null)}>{formError}</Alert>
              )}

              <Field label="여행 제목">
                <Input
                  required
                  maxLength={160}
                  value={title}
                  onChange={(e) => setTitle(e.target.value)}
                  placeholder="봄 부산 여행"
                  autoFocus
                />
              </Field>
              <Field label="목적지">
                <Input
                  required
                  maxLength={160}
                  value={destination}
                  onChange={(e) => setDestination(e.target.value)}
                  placeholder="부산"
                />
              </Field>
              <div className="grid grid-cols-2 gap-3">
                <Field label="시작일" hint="1900~9999년">
                  <Input
                    required
                    type="date"
                    min="1900-01-01"
                    max="9999-12-31"
                    value={startDate}
                    onChange={(e) => setStartDate(e.target.value)}
                  />
                </Field>
                <Field label="일수">
                  <Input
                    required
                    type="number"
                    min={1}
                    max={365}
                    value={dayCount}
                    onChange={(e) => setDayCount(Number(e.target.value))}
                  />
                </Field>
              </div>
              <details className="rounded-btn border border-border px-3 py-2.5">
                <summary className="cursor-pointer text-sm font-medium text-text-secondary">
                  고급 설정
                </summary>
                <div className="pt-3">
                  <Field label="여행 시간대" hint="기본값: 서울 (Asia/Seoul)">
                    <Input
                      required
                      value={zoneId}
                      onChange={(e) => setZoneId(e.target.value)}
                      placeholder="Asia/Seoul"
                    />
                  </Field>
                </div>
              </details>

              <div className="flex justify-end gap-2 pt-1">
                {plans.length > 0 && (
                  <Button
                    type="button"
                    variant="ghost"
                    onClick={() => setShowCreate(false)}
                    disabled={busy}
                  >
                    취소
                  </Button>
                )}
                <Button
                  type="submit"
                  disabled={
                    busy ||
                    !title.trim() ||
                    !destination.trim() ||
                    !isSupportedUiDate(startDate)
                  }
                >
                  {busy ? '만드는 중…' : '만들고 일정 짜기'}
                </Button>
              </div>
              </fieldset>
            </form>
          </Card>
        </div>
      )}

      <Toast message={toast} onClose={() => setToast(null)} />
    </Page>
  )
}
