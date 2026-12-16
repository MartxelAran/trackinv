import { createContext, useContext } from 'react'
import type { AccountStatus, Portfolio, PortfolioInput, SetupInput, User, RegistrationInput } from '../types/workspace'

export type Workspace = {
  user: User | null
  status: AccountStatus | null
  loading: boolean
  error: string | null
  authNotice: string | null
  portfolios: Portfolio[]
  activePortfolio: Portfolio | null
  selectPortfolio: (id: number) => void
  savePortfolio: (input: PortfolioInput, id?: number) => Promise<void>
  deletePortfolio: (id: number) => Promise<void>
  refreshPortfolios: () => Promise<void>
  signIn: (email: string, password: string) => Promise<boolean>
  completeMfa: (code: string) => Promise<void>
  setup: (input: SetupInput) => Promise<void>
  register: (input: RegistrationInput) => Promise<void>
  signOut: () => Promise<void>
  retry: () => void
}
export const WorkspaceContext = createContext<Workspace | null>(null)
export function useWorkspace() {
  const context = useContext(WorkspaceContext)
  if (!context) throw new Error('WorkspaceProvider is required')
  return context
}
