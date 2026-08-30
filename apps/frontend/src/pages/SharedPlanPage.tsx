import { useEffect, useRef, useState, type FormEvent } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { GitFork } from 'lucide-react'
import { errorMessage } from '../api/client'
import { forkSharedPlan, getSharedPlan } from '../api/sharedPlans'
import { Page } from '../components/layout/Page'
import { Alert } from '../components/ui/Alert'
import { Badge } from '../components/ui/Badge'
import { Button, ButtonLink } from '../components/ui/Button'
import { Card } from '../components/ui/Card'
import { EmptyState } from '../components/ui/EmptyState'
import { Field, Input } from '../components/ui/Input'
import { SharedPlanSkeleton } from '../components/ui/Skeleton'
import { Toast } from '../components/ui/Toast'
import { useOwner } from '../context/useOwner'
import {
  createIdempotencyKey,
  extractShareToken,
  formatDate,
  formatDateTime,
  formatTime,
  isSupportedUiDate,
} from '../lib/format'

export function SharedPlanPage() {
  const { shareToken: routeToken } = useParams()
  const navigate = useNavigate()
  const { ownerId } = useOwner()
  const queryClient = useQueryClient()

  const [tokenDraft, setTokenDraft] = useState(routeToken ?? '')
  const [startDate, setStartDate] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [toast, setToast] = useState<string | null>(null)
  const forkKeys = useRef(new Map<string, string>())

  const sharedQuery = useQuery({
    queryKey: ['shared-plan', routeToken],
    queryFn: () => getSharedPlan(routeToken!),
    enabled: Boolean(routeToken),
    retry: false,
  })

  const loadedShareToken = sharedQuery.data?.shareToken
  const sharedStartDate = sharedQuery.data?.plan.startDate
  const sharedDateNeedsReplacement = Boolean(
    sharedStartDate && !isSupportedUiDate(sharedStartDate),
  )

  useEffect(() => {
    if (sharedStartDate) {
      setStartDate(isSupportedUiDate(sharedStartDate) ? sharedStartDate : '')
    }
  }, [loadedShareToken, sharedStartDate])

  const forkMutation = useMutation({
    mutationFn: () => {
      const shareToken = sharedQuery.data!.shareToken
      const fingerprint = `${shareToken}:${startDate}`
      let idempotencyKey = forkKeys.current.get(fingerprint)
      if (!idempotencyKey) {
        idempotencyKey = createIdempotencyKey('fork')
        forkKeys.current.set(fingerprint, idempotencyKey)
      }
      return forkSharedPlan(ownerId, shareToken, startDate, idempotencyKey)
    },
    onSuccess: ({ data }) => {
      forkKeys.current.clear()
      void queryClient.invalidateQueries({ queryKey: ['plans', ownerId] })
      setToast('내 계획으로 복제했습니다.')
      navigate(`/plans/${data.planId}`)
    },
    onError: (err) => setError(errorMessage(err)),
  })

  function handleOpen(event: FormEvent) {
    event.preventDefault()
    const token = extractShareToken(tokenDraft)
    if (!token) return
    navigate(`/s/${encodeURIComponent(token)}`)
  }

  function handleFork(event?: FormEvent) {
    event?.preventDefault()
    setError(null)
    if (!isSupportedUiDate(startDate)) {
      setError('웹 화면에서는 1900년부터 9999년 사이의 올바른 날짜를 입력하세요.')
      return
    }
    forkMutation.mutate()
  }

  if (!routeToken) {
    return (
      <Page narrow>
        <div className="mb-8">
          <h1 className="text-2xl font-semibold tracking-tight text-text sm:text-[1.75rem]">
            공유 계획 가져오기
          </h1>
          <p className="mt-2 text-sm leading-relaxed text-text-secondary">
            받은 공유 링크나 토큰을 열어 내 일정으로 가져올 수 있습니다.
          </p>
        </div>
        <Card className="p-6">
          <form onSubmit={handleOpen} className="flex flex-col gap-4">
            <Field label="공유 토큰 또는 링크">
              <Input
                required
                value={tokenDraft}
                onChange={(e) => setTokenDraft(extractShareToken(e.target.value))}
                placeholder="공유 토큰 붙여넣기"
                autoFocus
              />
            </Field>
            <div className="flex justify-end">
              <Button type="submit" disabled={!tokenDraft.trim()}>
                계획 열기
              </Button>
            </div>
          </form>
        </Card>
      </Page>
    )
  }

  if (sharedQuery.isLoading) {
    return (
      <Page>
        <SharedPlanSkeleton />
      </Page>
    )
  }

  if (!sharedQuery.data) {
    return (
      <Page narrow>
        <div className="flex flex-col gap-4">
          {(sharedQuery.isError || error) && (
            <Alert>{error ?? errorMessage(sharedQuery.error)}</Alert>
          )}
          <EmptyState>
            <p className="text-sm font-medium text-text">공유 계획을 찾지 못했습니다</p>
            <p className="text-sm text-text-secondary">
              링크가 잘못되었거나 토큰이 유효하지 않을 수 있습니다.
            </p>
            <ButtonLink to="/import" variant="secondary" size="sm" className="mt-1">
              다시 입력
            </ButtonLink>
          </EmptyState>
        </div>
      </Page>
    )
  }

  const published = sharedQuery.data
  const { plan } = published

  return (
    <Page className="pb-28">
      <div className="mb-8 border-b border-border pb-6">
        <div className="mb-3 flex flex-wrap gap-2">
          <Badge tone="primary">공유된 일정</Badge>
          <Badge>{formatDateTime(published.publishedAt)} 발행</Badge>
        </div>
        <h1 className="text-2xl font-semibold tracking-tight text-text sm:text-[1.75rem]">
          {plan.title}
        </h1>
        <div className="mt-2 flex flex-wrap items-center gap-x-2 gap-y-1 text-sm text-text-secondary">
          <span>{plan.destination}</span>
          <span className="text-text-muted" aria-hidden>
            ·
          </span>
          <span>{formatDate(plan.startDate)} 시작</span>
          <span className="text-text-muted" aria-hidden>
            ·
          </span>
          <span>{plan.days.length}일</span>
          <span className="text-text-muted" aria-hidden>
            ·
          </span>
          <span>{plan.zoneId}</span>
        </div>
        {error && (
          <Alert className="mt-4" onDismiss={() => setError(null)}>
            {error}
          </Alert>
        )}
        {sharedDateNeedsReplacement && (
          <Alert className="mt-4">
            공유 일정의 시작일은 웹 편집 범위 밖입니다. 가져오려면 1900~9999년 사이의 새
            시작일을 선택하세요.
          </Alert>
        )}
      </div>

      <div className="grid gap-6 lg:grid-cols-[minmax(0,1fr)_280px]">
        <div className="flex flex-col gap-4">
          {plan.days.map((dayEntry) => {
            const items = [...dayEntry.items].sort((a, b) => a.sortOrder - b.sortOrder)
            return (
              <section
                key={dayEntry.dayNumber}
                className="overflow-hidden rounded-card border border-border bg-surface shadow-[var(--shadow-card)]"
              >
                <header className="flex items-center justify-between gap-3 border-b border-border bg-bg/80 px-5 py-3.5">
                  <strong className="text-sm font-semibold tracking-tight">
                    Day {dayEntry.dayNumber}
                  </strong>
                  <span className="text-xs font-medium text-text-secondary">
                    {formatDate(dayEntry.date)}
                  </span>
                </header>
                {items.length === 0 ? (
                  <div className="px-5 py-5 text-sm text-text-muted">일정 없음</div>
                ) : (
                  <div className="divide-y divide-border">
                    {items.map((item) => (
                      <div
                        key={item.itemId}
                        className="grid grid-cols-[72px_minmax(0,1fr)] gap-3 px-5 py-4"
                      >
                        <div className="font-mono text-sm font-medium text-primary">
                          {formatTime(item.localTime)}
                        </div>
                        <div>
                          <p className="font-semibold text-text">{item.placeSnapshot.name}</p>
                          <p className="mt-0.5 text-xs text-text-secondary">
                            {item.placeSnapshot.address || '주소 없음'}
                          </p>
                          {item.note && (
                            <p className="mt-1.5 text-sm text-text-secondary">{item.note}</p>
                          )}
                        </div>
                      </div>
                    ))}
                  </div>
                )}
              </section>
            )
          })}
        </div>

        {/* Desktop CTA */}
        <aside className="hidden lg:block lg:sticky lg:top-[4.5rem] lg:self-start">
          <Card className="border-primary-border p-5">
            <form onSubmit={handleFork} className="flex flex-col gap-4">
              <div>
                <h2 className="text-base font-semibold tracking-tight">이 계획 가져오기</h2>
                <p className="mt-1.5 text-sm leading-relaxed text-text-secondary">
                  스냅샷을 복사해 내가 편집할 수 있는 새 계획을 만듭니다. 시작일만 바꿔 적용할 수
                  있습니다.
                </p>
              </div>
              <Field label="내 시작일" hint="웹 화면에서는 1900년부터 9999년까지 선택할 수 있습니다.">
                <Input
                  type="date"
                  min="1900-01-01"
                  max="9999-12-31"
                  required
                  disabled={forkMutation.isPending}
                  value={startDate}
                  onChange={(e) => setStartDate(e.target.value)}
                />
              </Field>
              <Button
                type="submit"
                disabled={forkMutation.isPending || !isSupportedUiDate(startDate)}
              >
                <GitFork className="h-4 w-4" strokeWidth={2} />
                {forkMutation.isPending ? '가져오는 중…' : '내 계획으로 가져오기'}
              </Button>
              <ButtonLink to="/" variant="ghost" size="sm">
                내 계획으로 돌아가기
              </ButtonLink>
            </form>
          </Card>
        </aside>
      </div>

      {/* Mobile sticky CTA — primary path */}
      <div className="fixed inset-x-0 bottom-0 z-30 border-t border-border bg-surface/95 p-3 backdrop-blur-sm lg:hidden">
        <div className="mx-auto flex max-w-3xl flex-col gap-2">
          <label className="flex items-center gap-2 text-xs font-medium text-text-secondary">
            <span className="shrink-0">시작일</span>
            <Input
              type="date"
              min="1900-01-01"
              max="9999-12-31"
              required
              disabled={forkMutation.isPending}
              value={startDate}
              onChange={(e) => setStartDate(e.target.value)}
              className="min-h-9"
            />
          </label>
          <Button
            type="button"
            className="w-full"
            disabled={forkMutation.isPending || !isSupportedUiDate(startDate)}
            onClick={() => handleFork()}
          >
            <GitFork className="h-4 w-4" strokeWidth={2} />
            {forkMutation.isPending ? '복제 중…' : '이 계획 가져오기'}
          </Button>
        </div>
      </div>

      <Toast message={toast} onClose={() => setToast(null)} />
    </Page>
  )
}
