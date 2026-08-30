import { useContext } from 'react'
import { OwnerContext } from './owner-context'

export function useOwner() {
  const context = useContext(OwnerContext)
  if (!context) {
    throw new Error('useOwner must be used within OwnerProvider')
  }
  return context
}
