import { createContext } from 'react'

export type OwnerContextValue = {
  ownerId: string
  updateOwnerId: (next: string) => void
}

export const OwnerContext = createContext<OwnerContextValue | null>(null)
