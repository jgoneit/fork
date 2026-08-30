import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError, requestJson } from './client'
import { getPlace, listPlaces, registerPlace } from './places'
import {
  addPlanItem,
  changeStartDate,
  createPlan,
  getPlan,
  listMyPlans,
  publishPlan,
  reorderPlanItems,
} from './plans'
import { forkSharedPlan, getSharedPlan } from './sharedPlans'
import type { Place, PlanSummary, PublishedPlan, SharedPlan, TravelPlan } from './types'

const OWNER = 'd76d885f-da63-468f-a4f1-3aab4934b97d'
const PLAN_ID = '33333333-3333-4333-8333-333333333333'
const PLACE_ID = '44444444-4444-4444-8444-444444444444'

const PLAN: TravelPlan = {
  planId: PLAN_ID,
  title: '서울 주말 여행',
  destination: '서울',
  zoneId: 'Asia/Seoul',
  startDate: '2028-04-01',
  version: 0,
  contentRevision: 1,
  days: [{ dayNumber: 1, date: '2028-04-01', items: [] }],
  forked: false,
}

const PLACE: Place = {
  placeId: PLACE_ID,
  name: '경복궁',
  address: '서울특별시 종로구 사직로 161',
  latitude: 37.579617,
  longitude: 126.977041,
  version: 0,
  createdAt: '2028-03-01T00:00:00Z',
  updatedAt: '2028-03-01T00:00:00Z',
}

const PUBLISHED: PublishedPlan = {
  shareToken: 'share/token with spaces',
  publishedAt: '2028-04-01T00:00:00Z',
  plan: {
    title: PLAN.title,
    destination: PLAN.destination,
    zoneId: PLAN.zoneId,
    startDate: PLAN.startDate,
    days: PLAN.days,
  },
}

const SHARED: SharedPlan = {
  shareToken: PUBLISHED.shareToken,
  publishedAt: PUBLISHED.publishedAt,
  plan: PUBLISHED.plan,
}

const fetchMock = vi.fn<typeof fetch>()

beforeEach(() => {
  fetchMock.mockReset()
  vi.stubGlobal('fetch', fetchMock)
})

afterEach(() => {
  vi.unstubAllGlobals()
})

describe('HTTP API adapters', () => {
  it('creates and reads a plan with the owner header and response ETag', async () => {
    fetchMock
      .mockResolvedValueOnce(jsonResponse(PLAN, { status: 201, etag: '"0"' }))
      .mockResolvedValueOnce(jsonResponse(PLAN, { etag: '"0"' }))

    const input = {
      title: PLAN.title,
      destination: PLAN.destination,
      zoneId: PLAN.zoneId,
      startDate: PLAN.startDate,
      dayCount: 1,
    }
    await expect(createPlan(OWNER, input, 'create-plan-001')).resolves.toEqual({
      data: PLAN,
      etag: '"0"',
    })
    await expect(getPlan(OWNER, PLAN_ID)).resolves.toEqual({ data: PLAN, etag: '"0"' })

    expect(fetchMock).toHaveBeenNthCalledWith(
      1,
      '/api/v1/plans',
      expect.objectContaining({ method: 'POST', body: JSON.stringify(input) }),
    )
    expect(requestHeaders(0).get('X-Demo-Owner-Id')).toBe(OWNER)
    expect(requestHeaders(0).get('Idempotency-Key')).toBe('create-plan-001')
    expect(requestHeaders(0).get('Content-Type')).toBe('application/json')
    expect(requestHeaders(0).get('Accept')).toContain('application/problem+json')
    expect(fetchMock).toHaveBeenNthCalledWith(
      2,
      `/api/v1/plans/${PLAN_ID}`,
      expect.objectContaining({ headers: expect.any(Headers) }),
    )
  })

  it('sends optimistic-write headers and JSON bodies for plan mutations', async () => {
    const item = {
      itemId: '66666666-6666-4666-8666-666666666666',
      sortOrder: 0,
      placeId: PLACE_ID,
      placeSnapshot: {
        name: PLACE.name,
        address: PLACE.address,
        latitude: PLACE.latitude,
        longitude: PLACE.longitude,
      },
      localTime: '09:30:00',
      note: null,
    }
    const day = { ...PLAN.days[0]!, items: [item] }

    fetchMock
      .mockResolvedValueOnce(jsonResponse(item, { status: 201, etag: '"1"' }))
      .mockResolvedValueOnce(jsonResponse(day, { etag: '"2"' }))
      .mockResolvedValueOnce(jsonResponse({ ...PLAN, version: 3 }, { etag: '"3"' }))
      .mockResolvedValueOnce(jsonResponse(PUBLISHED, { status: 201, etag: '"3"' }))

    await addPlanItem(OWNER, PLAN_ID, 1, { placeId: PLACE_ID, localTime: '09:30' }, '"0"')
    await reorderPlanItems(OWNER, PLAN_ID, 1, [item.itemId], '"1"')
    await changeStartDate(OWNER, PLAN_ID, '2028-05-01', '"2"')
    await publishPlan(OWNER, PLAN_ID, '"3"')

    expect(fetchMock.mock.calls.map(([url]) => url)).toEqual([
      `/api/v1/plans/${PLAN_ID}/days/1/items`,
      `/api/v1/plans/${PLAN_ID}/days/1/items/order`,
      `/api/v1/plans/${PLAN_ID}/start-date`,
      `/api/v1/plans/${PLAN_ID}/publications`,
    ])
    expect(fetchMock.mock.calls.map(([, init]) => init?.method)).toEqual([
      'POST',
      'PUT',
      'PUT',
      'POST',
    ])
    expect(requestHeaders(0).get('If-Match')).toBe('"0"')
    expect(requestHeaders(1).get('If-Match')).toBe('"1"')
    expect(requestHeaders(2).get('If-Match')).toBe('"2"')
    expect(requestHeaders(3).get('If-Match')).toBe('"3"')
    expect(fetchMock.mock.calls[1]?.[1]?.body).toBe(JSON.stringify({ itemIds: [item.itemId] }))
    expect(fetchMock.mock.calls[2]?.[1]?.body).toBe(
      JSON.stringify({ startDate: '2028-05-01' }),
    )
  })

  it('loads bounded plan summaries and places from collection endpoints', async () => {
    const summaries: PlanSummary[] = [
      {
        planId: PLAN.planId,
        title: PLAN.title,
        destination: PLAN.destination,
        startDate: PLAN.startDate,
        dayCount: PLAN.days.length,
        updatedAt: '2028-04-02T00:00:00Z',
        forked: false,
      },
      {
        planId: '77777777-7777-4777-8777-777777777777',
        title: '서울 주말 여행 복사본',
        destination: PLAN.destination,
        startDate: '2028-05-01',
        dayCount: 2,
        updatedAt: '2028-04-03T00:00:00Z',
        forked: true,
      },
    ]
    fetchMock
      .mockResolvedValueOnce(jsonResponse(summaries))
      .mockResolvedValueOnce(jsonResponse([PLACE]))

    await expect(listMyPlans(OWNER)).resolves.toEqual(summaries)
    await expect(listPlaces()).resolves.toEqual([PLACE])

    expect(fetchMock.mock.calls.map(([url]) => url)).toEqual([
      '/api/v1/plans?limit=50',
      '/api/v1/places?limit=50',
    ])
    expect(requestHeaders(0).get('X-Demo-Owner-Id')).toBe(OWNER)
  })

  it('registers and reads places through encoded same-origin URLs', async () => {
    fetchMock
      .mockResolvedValueOnce(jsonResponse(PLACE, { status: 201 }))
      .mockResolvedValueOnce(jsonResponse(PLACE))

    await expect(
      registerPlace({ name: PLACE.name, address: PLACE.address }, 'create-place-001'),
    ).resolves.toEqual(PLACE)
    await expect(getPlace('place/id with spaces')).resolves.toEqual(PLACE)

    expect(fetchMock.mock.calls[0]?.[0]).toBe('/api/v1/places')
    expect(requestHeaders(0).get('Idempotency-Key')).toBe('create-place-001')
    expect(fetchMock.mock.calls[0]?.[1]?.body).toBe(
      JSON.stringify({ name: PLACE.name, address: PLACE.address }),
    )
    expect(fetchMock.mock.calls[1]?.[0]).toBe('/api/v1/places/place%2Fid%20with%20spaces')
  })

  it('reads and forks a shared plan with encoded tokens and idempotency headers', async () => {
    fetchMock
      .mockResolvedValueOnce(jsonResponse(SHARED))
      .mockResolvedValueOnce(jsonResponse(PLAN, { status: 201, etag: '"0"' }))

    await expect(getSharedPlan(SHARED.shareToken)).resolves.toEqual(SHARED)
    await expect(
      forkSharedPlan(OWNER, SHARED.shareToken, '2030-06-01', 'fork-request-001'),
    ).resolves.toEqual({ data: PLAN, etag: '"0"' })

    const encoded = 'share%2Ftoken%20with%20spaces'
    expect(fetchMock.mock.calls[0]?.[0]).toBe(`/api/v1/shared-plans/${encoded}`)
    expect(fetchMock.mock.calls[1]?.[0]).toBe(`/api/v1/shared-plans/${encoded}/forks`)
    expect(requestHeaders(1).get('X-Demo-Owner-Id')).toBe(OWNER)
    expect(requestHeaders(1).get('Idempotency-Key')).toBe('fork-request-001')
    expect(fetchMock.mock.calls[1]?.[1]?.body).toBe(
      JSON.stringify({ startDate: '2030-06-01' }),
    )
  })
})

describe('HTTP error handling', () => {
  it('preserves problem+json details and the actual response status', async () => {
    fetchMock.mockResolvedValueOnce(
      jsonResponse(
        {
          type: 'urn:fork:problem:stale_plan_version',
          title: 'Precondition Failed',
          status: 412,
          detail: 'If-Match does not match the current travel plan version',
          code: 'stale_plan_version',
        },
        { status: 412, contentType: 'application/problem+json' },
      ),
    )

    const error = await requestJson('/plans/stale').catch((reason: unknown) => reason)
    expect(error).toBeInstanceOf(ApiError)
    expect(error).toMatchObject({
      status: 412,
      message: 'If-Match does not match the current travel plan version',
      problem: { code: 'stale_plan_version', status: 412 },
    })
  })

  it('uses text errors when an intermediary does not return JSON', async () => {
    fetchMock.mockResolvedValueOnce(
      new Response('upstream unavailable', {
        status: 503,
        headers: { 'Content-Type': 'text/plain' },
      }),
    )

    await expect(requestJson('/plans')).rejects.toMatchObject({
      status: 503,
      message: 'upstream unavailable',
      problem: null,
    })
  })

  it('rejects malformed successful JSON instead of leaking an invalid shape', async () => {
    fetchMock.mockResolvedValueOnce(
      new Response('{"planId":', {
        status: 200,
        headers: { 'Content-Type': 'application/json' },
      }),
    )

    await expect(requestJson('/plans/broken')).rejects.toMatchObject({
      status: 200,
      message: '서버 응답을 해석할 수 없습니다.',
      problem: { code: 'invalid_response' },
    })
  })

  it('normalizes fetch failures as connection errors', async () => {
    fetchMock.mockRejectedValueOnce(new TypeError('fetch failed'))

    await expect(requestJson('/plans')).rejects.toMatchObject({
      status: 0,
      message: '서비스에 연결할 수 없습니다.',
      problem: null,
    })
  })
})

function requestHeaders(callIndex: number): Headers {
  return new Headers(fetchMock.mock.calls[callIndex]?.[1]?.headers)
}

function jsonResponse(
  body: unknown,
  options: { status?: number; etag?: string; contentType?: string } = {},
): Response {
  const headers = new Headers({
    'Content-Type': options.contentType ?? 'application/json',
  })
  if (options.etag) headers.set('ETag', options.etag)
  return new Response(JSON.stringify(body), {
    status: options.status ?? 200,
    headers,
  })
}
