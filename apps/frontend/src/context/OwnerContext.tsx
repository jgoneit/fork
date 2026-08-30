import {
  useCallback,
  useMemo,
  useState,
  type ReactNode,
} from 'react'
import { getOrCreateOwnerId, setOwnerId as persistOwnerId } from '../lib/owner'
import { OwnerContext } from './owner-context'

export function OwnerProvider({ children }: { children: ReactNode }) {
  const [ownerId, setOwnerIdState] = useState(() => getOrCreateOwnerId())

  const updateOwnerId = useCallback((next: string) => {
    const trimmed = next.trim()
    if (!trimmed) return
    persistOwnerId(trimmed)
    setOwnerIdState(trimmed)
  }, [])

  const value = useMemo(() => ({ ownerId, updateOwnerId }), [ownerId, updateOwnerId])

  return <OwnerContext.Provider value={value}>{children}</OwnerContext.Provider>
}
