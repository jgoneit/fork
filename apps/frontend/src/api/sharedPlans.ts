import {
  IDEMPOTENCY_HEADER,
  ownerHeaders,
  pathSegment,
  problemError,
  requestJson,
} from './client'
import type { SharedPlan, TravelPlan, Versioned } from './types'

/**
 * GET /api/v1/shared-plans/{shareToken}
 * Returns the immutable published snapshot.
 */
export async function getSharedPlan(shareToken: string): Promise<SharedPlan> {
  if (!shareToken?.trim()) {
    throw problemError(400, 'invalid_request', 'shareToken is required')
  }
  const { data } = await requestJson<SharedPlan>(
    `/shared-plans/${pathSegment(shareToken.trim())}`,
  )
  return data
}

/**
 * POST /api/v1/shared-plans/{shareToken}/forks
 * Headers: X-Demo-Owner-Id, Idempotency-Key
 * body: { startDate }
 * Copies the published snapshot into a new owned editable plan.
 */
export async function forkSharedPlan(
  ownerId: string,
  shareToken: string,
  startDate: string,
  idempotencyKey: string,
): Promise<Versioned<TravelPlan>> {
  const headers = new Headers(ownerHeaders(ownerId))
  if (!idempotencyKey) {
    throw problemError(400, 'invalid_request', 'Idempotency-Key is required')
  }
  headers.set(IDEMPOTENCY_HEADER, idempotencyKey)
  return requestJson<TravelPlan>(`/shared-plans/${pathSegment(shareToken.trim())}/forks`, {
    method: 'POST',
    headers,
    body: { startDate },
  })
}
