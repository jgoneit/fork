import type { ApiProblem, Versioned } from './types'

export const API_ROOT = '/api/v1'
export const OWNER_HEADER = 'X-Demo-Owner-Id'
export const IDEMPOTENCY_HEADER = 'Idempotency-Key'
export const IF_MATCH_HEADER = 'If-Match'

type JsonRequest = Omit<RequestInit, 'body'> & {
  body?: unknown
}

export class ApiError extends Error {
  readonly status: number
  readonly problem: ApiProblem | null

  constructor(status: number, message: string, problem: ApiProblem | null = null) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.problem = problem
  }
}

/**
 * Sends a same-origin JSON request and retains the response ETag for optimistic writes.
 */
export async function requestJson<T>(path: string, init: JsonRequest = {}): Promise<Versioned<T>> {
  const headers = new Headers(init.headers)
  headers.set('Accept', 'application/json, application/problem+json')

  let body: BodyInit | undefined
  if (init.body !== undefined) {
    headers.set('Content-Type', 'application/json')
    body = JSON.stringify(init.body)
  }

  let response: Response
  try {
    response = await fetch(apiUrl(path), {
      ...init,
      headers,
      body,
    })
  } catch (cause) {
    const error = new ApiError(0, '서비스에 연결할 수 없습니다.')
    error.cause = cause
    throw error
  }

  const text = await response.text()
  const parsed = parseJson(text)

  if (!response.ok) {
    throw responseError(response, text, parsed)
  }
  if (!text.trim() || parsed === INVALID_JSON) {
    throw problemError(
      response.status,
      'invalid_response',
      '서버 응답을 해석할 수 없습니다.',
    )
  }

  return {
    data: parsed as T,
    etag: response.headers.get('ETag'),
  }
}

export function ownerHeaders(ownerId: string): HeadersInit {
  requireOwner(ownerId)
  return { [OWNER_HEADER]: ownerId }
}

export function versionedHeaders(ownerId: string, ifMatch: string): HeadersInit {
  requireOwner(ownerId)
  parseIfMatch(ifMatch)
  return {
    [OWNER_HEADER]: ownerId,
    [IF_MATCH_HEADER]: ifMatch,
  }
}

export function apiUrl(path: string): string {
  const normalized = path.startsWith('/') ? path : `/${path}`
  return `${API_ROOT}${normalized}`
}

export function pathSegment(value: string | number): string {
  return encodeURIComponent(String(value))
}

export function problemError(
  status: number,
  code: string,
  detail: string,
  title?: string,
): ApiError {
  return new ApiError(status, detail, {
    type: `urn:fork:problem:${code}`,
    title: title ?? statusTitle(status),
    status,
    detail,
    code,
  })
}

function statusTitle(status: number): string {
  switch (status) {
    case 400:
      return 'Bad Request'
    case 404:
      return 'Not Found'
    case 409:
      return 'Conflict'
    case 412:
      return 'Precondition Failed'
    case 422:
      return 'Unprocessable Content'
    case 428:
      return 'Precondition Required'
    default:
      return 'Error'
  }
}

export function errorMessage(error: unknown): string {
  if (error instanceof ApiError) return error.message
  if (error instanceof Error) return error.message
  return '알 수 없는 오류가 발생했습니다.'
}

export function etagFromVersion(version: number): string {
  return `"${version}"`
}

function requireOwner(ownerId: string): void {
  if (!ownerId || !isUuid(ownerId)) {
    throw problemError(400, 'invalid_owner_id', 'X-Demo-Owner-Id must be a UUID')
  }
}

function isUuid(value: string): boolean {
  return /^[0-9a-f]{8}-[0-9a-f]{4}-[1-5][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i.test(
    value,
  )
}

const INVALID_JSON = Symbol('invalid-json')

function parseJson(text: string): unknown | typeof INVALID_JSON {
  if (!text.trim()) return INVALID_JSON
  try {
    return JSON.parse(text) as unknown
  } catch {
    return INVALID_JSON
  }
}

function responseError(
  response: Response,
  text: string,
  parsed: unknown | typeof INVALID_JSON,
): ApiError {
  if (parsed !== INVALID_JSON && isRecord(parsed)) {
    const problem = normalizeProblem(parsed, response.status)
    const message = firstString(problem.detail, problem.title, parsed.message, response.statusText)
      ?? `HTTP ${response.status}`
    return new ApiError(response.status, message, problem)
  }

  const message = firstString(
    parsed !== INVALID_JSON && typeof parsed === 'string' ? parsed : undefined,
    text,
    response.statusText,
  ) ?? `HTTP ${response.status}`
  return new ApiError(response.status, message)
}

function normalizeProblem(value: Record<string, unknown>, status: number): ApiProblem {
  return {
    type: stringValue(value.type),
    title: stringValue(value.title),
    status: numberValue(value.status) ?? status,
    detail: stringValue(value.detail),
    code: stringValue(value.code),
  }
}

function firstString(...values: unknown[]): string | undefined {
  return values.find((value): value is string => typeof value === 'string' && value.trim() !== '')
}

function stringValue(value: unknown): string | undefined {
  return typeof value === 'string' ? value : undefined
}

function numberValue(value: unknown): number | undefined {
  return typeof value === 'number' && Number.isFinite(value) ? value : undefined
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value)
}

export function parseIfMatch(ifMatch: string | null | undefined): number {
  if (!ifMatch) {
    throw problemError(428, 'if_match_required', 'If-Match is required for this operation')
  }
  const match = ifMatch.trim().match(/^"(\d+)"$/)
  if (!match) {
    throw problemError(
      400,
      'invalid_if_match',
      'If-Match must contain one quoted non-negative version',
    )
  }
  return Number(match[1])
}
