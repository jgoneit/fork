/** Domain types aligned with the backend API contract. */

export type ApiProblem = {
  type?: string
  title?: string
  status?: number
  detail?: string
  code?: string
}

export type Place = {
  placeId: string
  name: string
  address: string | null
  latitude: number | null
  longitude: number | null
  version: number
  createdAt: string
  updatedAt: string
}

/** Immutable place copy stored on a plan item. */
export type PlaceSnapshot = {
  name: string
  address: string | null
  latitude: number | null
  longitude: number | null
}

export type PlanItem = {
  itemId: string
  sortOrder: number
  placeId: string
  placeSnapshot: PlaceSnapshot
  localTime: string | null
  note: string | null
}

export type TravelDay = {
  dayNumber: number
  date: string
  items: PlanItem[]
}

export type TravelPlan = {
  planId: string
  title: string
  destination: string
  zoneId: string
  startDate: string
  version: number
  contentRevision: number
  days: TravelDay[]
  forked: boolean
}

/** Immutable snapshot embedded in a publication. */
export type PublishedPlanSnapshot = {
  title: string
  destination: string
  zoneId: string
  startDate: string
  days: TravelDay[]
}

export type PublishedPlan = {
  shareToken: string
  publishedAt: string
  plan: PublishedPlanSnapshot
}

/** Public shared-plan projection returned without owner-only publication metadata. */
export type SharedPlan = Pick<PublishedPlan, 'shareToken' | 'publishedAt' | 'plan'>

export type CreatePlanInput = {
  title: string
  destination: string
  zoneId: string
  startDate: string
  dayCount: number
}

export type RegisterPlaceInput = {
  name: string
  address?: string | null
  latitude?: number | null
  longitude?: number | null
}

export type AddItemInput = {
  placeId: string
  localTime?: string | null
  note?: string | null
}

export type ReorderItemsInput = {
  itemIds: string[]
}

export type ChangeStartDateInput = {
  startDate: string
}

export type ForkSharedPlanInput = {
  startDate: string
}

/** Response envelope that includes optimistic-concurrency ETag. */
export type Versioned<T> = {
  data: T
  etag: string | null
}

/** Summary derived by the frontend from the owned-plan collection response. */
export type PlanSummary = {
  planId: string
  title: string
  destination: string
  startDate: string
  dayCount: number
  updatedAt: string
  forked: boolean
}
