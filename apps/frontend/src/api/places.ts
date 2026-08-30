import { IDEMPOTENCY_HEADER, pathSegment, problemError, requestJson } from './client'
import type { Place, RegisterPlaceInput } from './types'

const DEFAULT_LIST_LIMIT = 50

/**
 * POST /api/v1/places
 * Header: Idempotency-Key
 * body: { name, address?, latitude?, longitude? }
 */
export async function registerPlace(
  input: RegisterPlaceInput,
  idempotencyKey: string,
): Promise<Place> {
  if (!input.name?.trim()) {
    throw problemError(400, 'invalid_request', 'name is required')
  }
  if (!idempotencyKey) {
    throw problemError(400, 'invalid_request', 'Idempotency-Key is required')
  }
  const { data } = await requestJson<Place>('/places', {
    method: 'POST',
    headers: { [IDEMPOTENCY_HEADER]: idempotencyKey },
    body: input,
  })
  return data
}

/**
 * GET /api/v1/places/{placeId}
 */
export async function getPlace(placeId: string): Promise<Place> {
  const { data } = await requestJson<Place>(`/places/${pathSegment(placeId)}`)
  return data
}

export async function listPlaces(): Promise<Place[]> {
  const { data } = await requestJson<Place[]>(`/places?limit=${DEFAULT_LIST_LIMIT}`)
  return data
}
