import { useEffect, useMemo, useRef, useState, type FormEvent } from 'react'
import { useParams } from 'react-router-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  ArrowDown,
  ArrowLeft,
  ArrowUp,
  Calendar,
  Copy,
  Link2,
  Plus,
} from 'lucide-react'
import { errorMessage } from '../api/client'
import { listPlaces, registerPlace } from '../api/places'
import {
  addPlanItem,
  changeStartDate,
  getPlan,
  publishPlan,
  reorderPlanItems,
} from '../api/plans'
import type { PlanItem, TravelPlan, Versioned } from '../api/types'
import { Page } from '../components/layout/Page'
import { Alert } from '../components/ui/Alert'
import { Badge } from '../components/ui/Badge'
import { Button, ButtonLink } from '../components/ui/Button'
import { Card } from '../components/ui/Card'
import { EmptyState } from '../components/ui/EmptyState'
import { Field, Input, TextArea } from '../components/ui/Input'
import { PlanDetailSkeleton } from '../components/ui/Skeleton'
import { Toast } from '../components/ui/Toast'
import { useOwner } from '../context/useOwner'
import { cn } from '../lib/cn'
import { createIdempotencyKey, formatDate, formatTime, isSupportedUiDate, shareUrl } from '../lib/format'

export function PlanDetailPage() {
  const { planId = '' } = useParams()
  const { ownerId } = useOwner()
  const queryClient = useQueryClient()

  const [day, setDay] = useState(1)
  const [selectedPlaceId, setSelectedPlaceId] = useState('')
  const [mode, setMode] = useState<'pick' | 'new'>('pick')
  const [newPlaceName, setNewPlaceName] = useState('')
  const [newPlaceAddress, setNewPlaceAddress] = useState('')
  const [localTime, setLocalTime] = useState('')
  const [note, setNote] = useState('')
  const [startDateDraft, setStartDateDraft] = useState('')
  const [shareToken, setShareToken] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [toast, setToast] = useState<string | null>(null)
  const registeredPlace = useRef<{
    fingerprint: string
    idempotencyKey: string
    placeId: string | null
  } | null>(null)
  const planQueryKey = ['plan', ownerId, planId] as const

  const planQuery = useQuery({
    queryKey: planQueryKey,
    queryFn: () => getPlan(ownerId, planId),
    enabled: Boolean(planId),
  })

  const placesQuery = useQuery({
    queryKey: ['places'],
    queryFn: listPlaces,
  })

  const plan = planQuery.data?.data ?? null
  const etag = planQuery.data?.etag ?? null
  const loadedPlanId = plan?.planId
  const loadedStartDate = plan?.startDate
  const loadedDateNeedsReplacement = Boolean(
    loadedStartDate && !isSupportedUiDate(loadedStartDate),
  )
  const dayCount = plan?.days.length ?? 0
  const firstDayNumber = plan?.days[0]?.dayNumber ?? 1

  useEffect(() => {
    if (loadedStartDate) {
      setStartDateDraft(isSupportedUiDate(loadedStartDate) ? loadedStartDate : '')
    }
  }, [loadedPlanId, loadedStartDate])

  useEffect(() => {
    if (!loadedPlanId) return
    setDay((current) => (current >= 1 && current <= dayCount ? current : firstDayNumber))
  }, [loadedPlanId, dayCount, firstDayNumber])

  const currentDay = useMemo(
    () => plan?.days.find((entry) => entry.dayNumber === day),
    [plan, day],
  )

  const invalidatePlan = async () => {
    await Promise.all([
      queryClient.invalidateQueries({ queryKey: planQueryKey }),
      queryClient.invalidateQueries({ queryKey: ['plans', ownerId] }),
    ])
  }

  const updateCachedPlan = (
    nextEtag: string | null,
    update: (current: TravelPlan) => TravelPlan,
  ) => {
    queryClient.setQueryData<Versioned<TravelPlan>>(planQueryKey, (current) =>
      current
        ? {
            data: update(current.data),
            etag: nextEtag ?? current.etag,
          }
        : current,
    )
  }

  const addItemMutation = useMutation({
    mutationFn: async ({ dayNumber }: { dayNumber: number }) => {
      if (!plan || !etag) throw new Error('최신 상태를 불러오지 못했습니다.')

      let placeId = selectedPlaceId
      if (mode === 'new') {
        const name = newPlaceName.trim()
        const address = newPlaceAddress.trim() || null
        const fingerprint = JSON.stringify([name, address])
        if (
          registeredPlace.current?.fingerprint === fingerprint &&
          registeredPlace.current.placeId
        ) {
          placeId = registeredPlace.current.placeId
        } else {
          const idempotencyKey =
            registeredPlace.current?.fingerprint === fingerprint
              ? registeredPlace.current.idempotencyKey
              : createIdempotencyKey('place')
          registeredPlace.current = { fingerprint, idempotencyKey, placeId: null }
          const place = await registerPlace({ name, address }, idempotencyKey)
          placeId = place.placeId
          registeredPlace.current = { fingerprint, idempotencyKey, placeId }
          await queryClient.invalidateQueries({ queryKey: ['places'] })
          setSelectedPlaceId(placeId)
        }
      }
      if (!placeId) throw new Error('장소를 선택하거나 새로 추가하세요.')

      return addPlanItem(
        ownerId,
        plan.planId,
        dayNumber,
        {
          placeId,
          localTime: localTime || null,
          note: note.trim() || null,
        },
        etag,
      )
    },
    onSuccess: async ({ data, etag: nextEtag }, { dayNumber }) => {
      updateCachedPlan(nextEtag, (current) => ({
        ...current,
        days: current.days.map((entry) =>
          entry.dayNumber === dayNumber
            ? {
                ...entry,
                items: [...entry.items.filter((item) => item.itemId !== data.itemId), data],
              }
            : entry,
        ),
      }))
      registeredPlace.current = null
      setNewPlaceName('')
      setNewPlaceAddress('')
      setLocalTime('')
      setNote('')
      setMode('pick')
      setError(null)
      setToast('일정을 추가했습니다.')
      await invalidatePlan()
    },
    onError: async (err) => {
      setError(errorMessage(err))
      if (isStale(err)) await invalidatePlan()
    },
  })

  const reorderMutation = useMutation({
    mutationFn: async ({ itemIds }: { itemIds: string[] }) => {
      if (!plan || !etag) throw new Error('최신 상태를 불러오지 못했습니다.')
      return reorderPlanItems(ownerId, plan.planId, day, itemIds, etag)
    },
    onSuccess: async ({ data, etag: nextEtag }) => {
      updateCachedPlan(nextEtag, (current) => ({
        ...current,
        days: current.days.map((entry) =>
          entry.dayNumber === data.dayNumber ? data : entry,
        ),
      }))
      setToast('순서를 바꿨습니다.')
      setError(null)
      await invalidatePlan()
    },
    onError: async (err) => {
      setError(errorMessage(err))
      if (isStale(err)) await invalidatePlan()
    },
  })

  const startDateMutation = useMutation({
    mutationFn: async () => {
      if (!plan || !etag) throw new Error('최신 상태를 불러오지 못했습니다.')
      return changeStartDate(ownerId, plan.planId, startDateDraft, etag)
    },
    onSuccess: async (result) => {
      queryClient.setQueryData<Versioned<TravelPlan>>(planQueryKey, result)
      setToast('시작일을 변경했습니다.')
      setError(null)
      await invalidatePlan()
    },
    onError: async (err) => {
      setError(errorMessage(err))
      if (isStale(err)) await invalidatePlan()
    },
  })

  const publishMutation = useMutation({
    mutationFn: async () => {
      if (!plan || !etag) throw new Error('최신 상태를 불러오지 못했습니다.')
      return publishPlan(ownerId, plan.planId, etag)
    },
    onSuccess: async ({ data }) => {
      setShareToken(data.shareToken)
      setToast('공유 링크를 만들었습니다.')
      setError(null)
      await invalidatePlan()
    },
    onError: async (err) => {
      setError(errorMessage(err))
      if (isStale(err)) await invalidatePlan()
    },
  })

  const busy =
    addItemMutation.isPending ||
    reorderMutation.isPending ||
    startDateMutation.isPending ||
    publishMutation.isPending ||
    planQuery.isFetching ||
    Boolean(plan && planQuery.isError)

  function handleAddItem(event: FormEvent) {
    event.preventDefault()
    addItemMutation.mutate({ dayNumber: day })
  }

  function handleMove(item: PlanItem, direction: -1 | 1) {
    if (!currentDay) return
    const ordered = [...currentDay.items].sort((a, b) => a.sortOrder - b.sortOrder)
    const index = ordered.findIndex((entry) => entry.itemId === item.itemId)
    const next = index + direction
    if (index < 0 || next < 0 || next >= ordered.length) return
    const reordered = [...ordered]
    const [moved] = reordered.splice(index, 1)
    reordered.splice(next, 0, moved)
    reorderMutation.mutate({ itemIds: reordered.map((entry) => entry.itemId) })
  }

  function handleStartDate(event: FormEvent) {
    event.preventDefault()
    if (!isSupportedUiDate(startDateDraft)) {
      setError('웹 화면에서는 1900년부터 9999년 사이의 올바른 날짜를 입력하세요.')
      return
    }
    startDateMutation.mutate()
  }

  async function copyShareLink() {
    if (!shareToken) return
    const url = shareUrl(shareToken)
    try {
      await navigator.clipboard.writeText(url)
      setToast('공유 링크를 복사했습니다.')
    } catch {
      setToast(url)
    }
  }

  if (planQuery.isLoading) {
    return (
      <Page>
        <PlanDetailSkeleton />
      </Page>
    )
  }

  if (!plan) {
    return (
      <Page>
        <div className="flex flex-col gap-4">
          {planQuery.isError && <Alert>{errorMessage(planQuery.error)}</Alert>}
          <EmptyState>
            <p className="text-sm font-medium text-text">이 계획을 열 수 없습니다</p>
            <p className="text-sm text-text-secondary">
              존재하지 않거나 다른 소유자의 계획일 수 있습니다.
            </p>
            <ButtonLink to="/" variant="secondary" size="sm" className="mt-1">
              내 계획으로
            </ButtonLink>
          </EmptyState>
        </div>
      </Page>
    )
  }

  const places = placesQuery.data ?? []
  const orderedItems = currentDay
    ? [...currentDay.items].sort((a, b) => a.sortOrder - b.sortOrder)
    : []

  return (
    <Page className="pb-24 lg:pb-8">
      <div className="mb-8 flex flex-col gap-4">
        <div className="flex flex-wrap items-start justify-between gap-3">
          <div className="min-w-0">
            <ButtonLink to="/" variant="ghost" size="sm" className="-ml-2 mb-2 text-text-secondary">
              <ArrowLeft className="h-4 w-4" strokeWidth={2} />
              내 계획
            </ButtonLink>
            <h1 className="text-2xl font-semibold tracking-tight text-text sm:text-[1.75rem]">
              {plan.title}
            </h1>
            <div className="mt-2 flex flex-wrap items-center gap-x-2 gap-y-1 text-sm text-text-secondary">
              <span>{plan.destination}</span>
              <span className="text-text-muted" aria-hidden>
                ·
              </span>
              <span className="inline-flex items-center gap-1">
                <Calendar className="h-3.5 w-3.5" strokeWidth={2} />
                {formatDate(plan.startDate)} 시작
              </span>
              <span className="text-text-muted" aria-hidden>
                ·
              </span>
              <span>{plan.days.length}일</span>
              {plan.forked && (
                <>
                  <span className="text-text-muted" aria-hidden>
                    ·
                  </span>
                  <Badge tone="primary">가져온 계획</Badge>
                </>
              )}
            </div>
          </div>
          <Button
            type="button"
            onClick={() => publishMutation.mutate()}
            disabled={busy}
          >
            <Link2 className="h-4 w-4" strokeWidth={2} />
            {publishMutation.isPending ? '발행 중…' : '공유 링크 만들기'}
          </Button>
        </div>

        {error && <Alert onDismiss={() => setError(null)}>{error}</Alert>}
        {planQuery.isError && (
          <Alert>
            <div className="flex flex-col items-start gap-2">
              <p>최신 계획 상태를 불러오지 못했습니다. 다시 불러온 뒤 편집을 계속하세요.</p>
              <Button
                type="button"
                size="sm"
                variant="secondary"
                disabled={planQuery.isFetching}
                onClick={() => void planQuery.refetch()}
              >
                {planQuery.isFetching ? '불러오는 중…' : '계획 다시 불러오기'}
              </Button>
            </div>
          </Alert>
        )}
        {loadedDateNeedsReplacement && (
          <Alert>
            현재 시작일은 웹 편집 범위 밖입니다. 변경하려면 1900~9999년 사이의 날짜를
            선택하세요.
          </Alert>
        )}

        {shareToken && (
          <div className="rounded-card border border-primary-border bg-primary-soft p-4">
            <p className="text-sm font-semibold text-primary">공유 링크가 준비되었습니다</p>
            <p className="mt-1 text-xs leading-relaxed text-text-secondary">
              링크를 만든 시점의 일정이 공유됩니다. 이후 변경 내용은 이 링크에 반영되지 않습니다.
            </p>
            <code className="mt-3 block break-all rounded-btn border border-border bg-surface px-3 py-2.5 font-mono text-xs text-text">
              {shareUrl(shareToken)}
            </code>
            <div className="mt-3 flex flex-wrap gap-2">
              <Button type="button" size="sm" onClick={() => void copyShareLink()}>
                <Copy className="h-3.5 w-3.5" strokeWidth={2} />
                링크 복사
              </Button>
              <ButtonLink
                to={`/s/${encodeURIComponent(shareToken)}`}
                size="sm"
                variant="secondary"
              >
                공유 페이지 보기
              </ButtonLink>
            </div>
          </div>
        )}
      </div>

      <div className="grid gap-6 lg:grid-cols-[minmax(0,1fr)_280px]">
        <div>
          {/* Day sections as vertical timeline */}
          <div className="mb-4 flex flex-wrap gap-2">
            {plan.days.map((entry) => (
              <button
                key={entry.dayNumber}
                type="button"
                disabled={busy}
                onClick={() => setDay(entry.dayNumber)}
                className={cn(
                  'min-h-9 rounded-btn border px-3.5 text-sm font-medium transition-colors duration-150',
                  day === entry.dayNumber
                    ? 'border-primary bg-primary text-white'
                    : 'border-border bg-surface text-text-secondary hover:border-border-strong hover:text-text',
                )}
              >
                Day {entry.dayNumber}
                {entry.items.length > 0 ? (
                  <span className="ml-1 opacity-80">· {entry.items.length}</span>
                ) : null}
              </button>
            ))}
          </div>

          <Card className="p-0 overflow-hidden">
            <div className="flex items-center justify-between gap-3 border-b border-border px-5 py-4">
              <div>
                <h2 className="text-base font-semibold tracking-tight">
                  Day {currentDay?.dayNumber}
                </h2>
                <p className="mt-0.5 text-xs font-medium text-text-secondary">
                  {currentDay ? formatDate(currentDay.date) : ''}
                </p>
              </div>
              <Badge>{currentDay?.items.length ?? 0}곳</Badge>
            </div>

            {!currentDay || orderedItems.length === 0 ? (
              <div className="px-5 py-12 text-center">
                <p className="text-sm font-medium text-text">아직 일정이 비어 있습니다</p>
                <p className="mt-1 text-sm text-text-secondary">
                  아래에서 장소를 골라 이 날에 추가하세요.
                </p>
              </div>
            ) : (
              <ol className="divide-y divide-border">
                {orderedItems.map((item, index) => (
                  <li
                    key={item.itemId}
                    className="group grid grid-cols-[72px_minmax(0,1fr)_auto] gap-3 px-5 py-4 transition-colors duration-150 hover:bg-stone-50/80"
                  >
                    <div className="pt-0.5 font-mono text-sm font-medium text-primary">
                      {formatTime(item.localTime)}
                    </div>
                    <div className="min-w-0">
                      <p className="font-semibold text-text">{item.placeSnapshot.name}</p>
                      <p className="mt-0.5 text-xs text-text-secondary">
                        {item.placeSnapshot.address || '주소 없음'}
                      </p>
                      {item.note && (
                        <p className="mt-1.5 text-sm text-text-secondary">{item.note}</p>
                      )}
                    </div>
                    <div className="flex gap-0.5 opacity-100 sm:opacity-0 sm:group-hover:opacity-100 transition-opacity duration-150">
                      <Button
                        type="button"
                        size="sm"
                        variant="ghost"
                        disabled={busy || index === 0}
                        onClick={() => handleMove(item, -1)}
                        aria-label="위로"
                        className="min-h-8 px-2"
                      >
                        <ArrowUp className="h-4 w-4" strokeWidth={2} />
                      </Button>
                      <Button
                        type="button"
                        size="sm"
                        variant="ghost"
                        disabled={busy || index === orderedItems.length - 1}
                        onClick={() => handleMove(item, 1)}
                        aria-label="아래로"
                        className="min-h-8 px-2"
                      >
                        <ArrowDown className="h-4 w-4" strokeWidth={2} />
                      </Button>
                    </div>
                  </li>
                ))}
              </ol>
            )}
          </Card>
        </div>

        <aside className="flex flex-col gap-4 lg:sticky lg:top-[4.5rem] lg:self-start">
          <Card>
            <form onSubmit={handleAddItem} className="flex flex-col gap-4">
              <fieldset disabled={busy} className="m-0 flex min-w-0 flex-col gap-4 border-0 p-0">
              <div>
                <h2 className="text-base font-semibold tracking-tight">일정 추가</h2>
                <p className="mt-0.5 text-xs text-text-secondary">
                  Day {day} · 장소 정보는 일정에 추가한 시점 기준으로 저장됩니다
                </p>
              </div>

              <div className="flex gap-2">
                <Button
                  type="button"
                  size="sm"
                  variant={mode === 'pick' ? 'primary' : 'secondary'}
                  onClick={() => setMode('pick')}
                >
                  장소 선택
                </Button>
                <Button
                  type="button"
                  size="sm"
                  variant={mode === 'new' ? 'primary' : 'secondary'}
                  onClick={() => setMode('new')}
                >
                  새 장소
                </Button>
              </div>

              {mode === 'pick' ? (
                placesQuery.isError ? (
                  <div className="flex flex-col gap-3">
                    <Alert>{errorMessage(placesQuery.error)}</Alert>
                    <Button
                      type="button"
                      size="sm"
                      variant="secondary"
                      onClick={() => void placesQuery.refetch()}
                    >
                      장소 목록 다시 불러오기
                    </Button>
                  </div>
                ) : placesQuery.isLoading ? (
                  <div className="rounded-btn border border-border px-3 py-6 text-center">
                    <p className="text-sm text-text-secondary">장소를 불러오는 중…</p>
                  </div>
                ) : places.length === 0 ? (
                  <div className="rounded-btn border border-dashed border-border px-3 py-6 text-center">
                    <p className="text-sm text-text-secondary">등록된 장소가 없습니다.</p>
                    <Button
                      type="button"
                      size="sm"
                      variant="ghost"
                      className="mt-2"
                      onClick={() => setMode('new')}
                    >
                      새 장소 추가
                    </Button>
                  </div>
                ) : (
                  <div className="flex max-h-48 flex-col gap-1.5 overflow-auto">
                    {places.map((place) => (
                      <button
                        key={place.placeId}
                        type="button"
                        onClick={() => setSelectedPlaceId(place.placeId)}
                        className={cn(
                          'w-full rounded-btn border px-3 py-2.5 text-left transition-colors duration-150',
                          selectedPlaceId === place.placeId
                            ? 'border-primary bg-primary-soft'
                            : 'border-border hover:bg-bg',
                        )}
                      >
                        <span className="block text-sm font-medium text-text">{place.name}</span>
                        <span className="mt-0.5 block text-xs text-text-secondary">
                          {place.address || '주소 없음'}
                        </span>
                      </button>
                    ))}
                  </div>
                )
              ) : (
                <div className="flex flex-col gap-3">
                  <Field label="장소 이름">
                    <Input
                      required={mode === 'new'}
                      value={newPlaceName}
                      onChange={(e) => setNewPlaceName(e.target.value)}
                      placeholder="광안리 해수욕장"
                    />
                  </Field>
                  <Field label="주소 (선택)">
                    <Input
                      value={newPlaceAddress}
                      onChange={(e) => setNewPlaceAddress(e.target.value)}
                      placeholder="부산 수영구 …"
                    />
                  </Field>
                </div>
              )}

              <Field label="시간 (선택)">
                <Input
                  type="time"
                  value={localTime}
                  onChange={(e) => setLocalTime(e.target.value)}
                />
              </Field>
              <Field label="메모 (선택)">
                <TextArea
                  value={note}
                  onChange={(e) => setNote(e.target.value)}
                  placeholder="입장권 미리 구매"
                  maxLength={2000}
                />
              </Field>

              <Button
                type="submit"
                disabled={
                  busy ||
                  (mode === 'pick' ? !selectedPlaceId : !newPlaceName.trim())
                }
              >
                <Plus className="h-4 w-4" strokeWidth={2} />
                {addItemMutation.isPending ? '추가 중…' : '이 날에 추가'}
              </Button>
              </fieldset>
            </form>
          </Card>

          <Card>
            <form onSubmit={handleStartDate} className="flex flex-col gap-3">
              <h2 className="text-base font-semibold tracking-tight">시작일 변경</h2>
              <Field
                label="새 시작일"
                hint="일차와 항목은 유지됩니다. 웹 화면에서는 1900~9999년을 지원합니다."
              >
                <Input
                  type="date"
                  min="1900-01-01"
                  max="9999-12-31"
                  required
                  disabled={busy}
                  value={startDateDraft}
                  onChange={(e) => setStartDateDraft(e.target.value)}
                />
              </Field>
              <Button
                type="submit"
                variant="secondary"
                disabled={busy || !isSupportedUiDate(startDateDraft)}
              >
                {startDateMutation.isPending ? '적용 중…' : '날짜 적용'}
              </Button>
            </form>
          </Card>
        </aside>
      </div>

      {/* Mobile primary publish action */}
      {!shareToken && (
        <div className="fixed inset-x-0 bottom-0 z-30 border-t border-border bg-surface/95 p-3 backdrop-blur-sm lg:hidden">
          <Button
            type="button"
            className="w-full"
            disabled={busy}
            onClick={() => publishMutation.mutate()}
          >
            <Link2 className="h-4 w-4" strokeWidth={2} />
            {publishMutation.isPending ? '발행 중…' : '공유 링크 만들기'}
          </Button>
        </div>
      )}

      <Toast message={toast} onClose={() => setToast(null)} />
    </Page>
  )
}

function isStale(err: unknown): boolean {
  return Boolean(
    err &&
      typeof err === 'object' &&
      'status' in err &&
      (err as { status: number }).status === 412,
  )
}
