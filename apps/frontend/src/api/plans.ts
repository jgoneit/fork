import {
  IDEMPOTENCY_HEADER,
  ownerHeaders,
  pathSegment,
  problemError,
  requestJson,
  versionedHeaders,
} from './client'
import type {
  AddItemInput,
  CreatePlanInput,
  PlanItem,
  PlanSummary,
  PublishedPlan,
  TravelDay,
  TravelPlan,
  Versioned,
} from './types'

const DEFAULT_LIST_LIMIT = 50

/**
 * POST /api/v1/plans
 * Headers: X-Demo-Owner-Id, Idempotency-Key
 */
export async function createPlan(
  ownerId: string,
  input: CreatePlanInput,
  idempotencyKey: string,
): Promise<Versioned<TravelPlan>> {
  if (!input.title?.trim() || !input.destination?.trim()) {
    throw problemError(400, 'invalid_request', 'title and destination are required')
  }
  if (input.dayCount < 1 || input.dayCount > 365) {
    throw problemError(400, 'invalid_request', 'dayCount must be between 1 and 365')
  }
  if (!idempotencyKey) {
    throw problemError(400, 'invalid_request', 'Idempotency-Key is required')
  }
  const headers = new Headers(ownerHeaders(ownerId))
  headers.set(IDEMPOTENCY_HEADER, idempotencyKey)
  return requestJson<TravelPlan>('/plans', {
    method: 'POST',
    headers,
    body: input,
  })
}

/**
 * GET /api/v1/plans/{planId}
 * Header: X-Demo-Owner-Id
 */
export async function getPlan(
  ownerId: string,
  planId: string,
): Promise<Versioned<TravelPlan>> {
  return requestJson<TravelPlan>(`/plans/${pathSegment(planId)}`, {
    headers: ownerHeaders(ownerId),
  })
}

/**
 * POST /api/v1/plans/{planId}/days/{dayNumber}/items
 * Headers: X-Demo-Owner-Id, If-Match
 * body: { placeId, localTime?, note? }
 * Place snapshot is frozen on the item at write time.
 */
export async function addPlanItem(
  ownerId: string,
  planId: string,
  dayNumber: number,
  input: AddItemInput,
  ifMatch: string,
): Promise<Versioned<PlanItem>> {
  return requestJson<PlanItem>(
    `/plans/${pathSegment(planId)}/days/${pathSegment(dayNumber)}/items`,
    {
      method: 'POST',
      headers: versionedHeaders(ownerId, ifMatch),
      body: input,
    },
  )
}

/**
 * PUT /api/v1/plans/{planId}/days/{dayNumber}/items/order
 * Headers: X-Demo-Owner-Id, If-Match
 * body: { itemIds }
 */
export async function reorderPlanItems(
  ownerId: string,
  planId: string,
  dayNumber: number,
  itemIds: string[],
  ifMatch: string,
): Promise<Versioned<TravelDay>> {
  return requestJson<TravelDay>(
    `/plans/${pathSegment(planId)}/days/${pathSegment(dayNumber)}/items/order`,
    {
      method: 'PUT',
      headers: versionedHeaders(ownerId, ifMatch),
      body: { itemIds },
    },
  )
}

/**
 * PUT /api/v1/plans/{planId}/start-date
 * Headers: X-Demo-Owner-Id, If-Match
 * body: { startDate }
 */
export async function changeStartDate(
  ownerId: string,
  planId: string,
  startDate: string,
  ifMatch: string,
): Promise<Versioned<TravelPlan>> {
  return requestJson<TravelPlan>(`/plans/${pathSegment(planId)}/start-date`, {
    method: 'PUT',
    headers: versionedHeaders(ownerId, ifMatch),
    body: { startDate },
  })
}

/**
 * POST /api/v1/plans/{planId}/publications
 * Headers: X-Demo-Owner-Id, If-Match
 * Creates an immutable snapshot and returns shareToken.
 */
export async function publishPlan(
  ownerId: string,
  planId: string,
  ifMatch: string,
): Promise<Versioned<PublishedPlan>> {
  return requestJson<PublishedPlan>(`/plans/${pathSegment(planId)}/publications`, {
    method: 'POST',
    headers: versionedHeaders(ownerId, ifMatch),
  })
}

export async function listMyPlans(ownerId: string): Promise<PlanSummary[]> {
  const { data } = await requestJson<PlanSummary[]>(`/plans?limit=${DEFAULT_LIST_LIMIT}`, {
    headers: ownerHeaders(ownerId),
  })
  return data
}
