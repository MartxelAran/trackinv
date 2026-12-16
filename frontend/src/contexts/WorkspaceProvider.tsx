import { useCallback, useEffect, useState } from 'react'
import type { ReactNode } from 'react'
import axios from 'axios'
import * as account from '../services/accountService'
import { getImportErrorMessage } from '../services/importService'
import type { AccountStatus, Portfolio, PortfolioInput, SetupInput, User, RegistrationInput } from '../types/workspace'
import { WorkspaceContext } from './WorkspaceContext'

function remember(userId: number, portfolioId: number | null) {
  const key = `trackinv:portfolio:${userId}`
  try {
    if (portfolioId === null) localStorage.removeItem(key)
    else localStorage.setItem(key, String(portfolioId))
  } catch { /* Storage is optional. */ }
}

export default function WorkspaceProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<User | null>(null)
  const [status, setStatus] = useState<AccountStatus | null>(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)
  const [authNotice, setAuthNotice] = useState<string | null>(null)
  const [portfolios, setPortfolios] = useState<Portfolio[]>([])
  const [activeId, setActiveId] = useState<number | null>(null)

  const load = useCallback(async (initialStatus?: AccountStatus) => {
    try {
      const state = initialStatus ?? await account.accountStatus()
      setStatus(state)
      await account.refreshCsrf()
      if (!state.initialized) { setUser(null); return }
      let authenticated: User
      try { authenticated = await account.currentUser() } catch (requestError) {
        if (axios.isAxiosError(requestError) && requestError.response?.status === 401) { setUser(null); return }
        throw requestError
      }
      const available = await account.listPortfolios()
      let remembered = ''
      try { remembered = localStorage.getItem(`trackinv:portfolio:${authenticated.id}`) ?? '' } catch { /* Storage is optional. */ }
      const selected = available.find((item) => String(item.id) === remembered) ?? available[0]
      account.selectApiPortfolio(selected?.id ?? null)
      setActiveId(selected?.id ?? null)
      setPortfolios(available)
      setUser(authenticated)
      setError(null)
      setAuthNotice(null)
    } catch (requestError) { setError(getImportErrorMessage(requestError)) }
    finally { setLoading(false) }
  }, [])

  useEffect(() => {
    let cancelled = false
    account.accountStatus().then((state) => { if (!cancelled) void load(state) })
      .catch((requestError: unknown) => { if (!cancelled) { setError(getImportErrorMessage(requestError)); setLoading(false) } })
    return () => { cancelled = true }
  }, [load])
  useEffect(() => {
    function expired() {
      account.selectApiPortfolio(null); setUser(null); setPortfolios([]); setActiveId(null)
      setAuthNotice('Tu sesión ha caducado o ya no es válida. Vuelve a iniciar sesión para continuar.')
    }
    window.addEventListener('trackinv:session-expired', expired)
    return () => window.removeEventListener('trackinv:session-expired', expired)
  }, [])

  function selectPortfolio(id: number) {
    if (!user || !portfolios.some((item) => item.id === id)) return
    account.selectApiPortfolio(id)
    remember(user.id, id)
    setActiveId(id)
  }

  async function savePortfolio(input: PortfolioInput, id?: number) {
    const saved = await account.savePortfolio(input, id)
    setPortfolios((current) => id ? current.map((item) => item.id === id ? saved : item) : [...current, saved])
    account.selectApiPortfolio(saved.id)
    if (user) remember(user.id, saved.id)
    setActiveId(saved.id)
  }

  async function deletePortfolio(id: number) {
    await account.deletePortfolio(id)
    setPortfolios(current => current.filter(item => item.id !== id))
    if (activeId === id) {
      const nextId = portfolios.find(item => item.id !== id)?.id ?? null
      account.selectApiPortfolio(nextId)
      if (user) remember(user.id, nextId)
      setActiveId(nextId)
    }
  }

  async function signIn(email: string, password: string) {
    if (!await account.login(email, password)) return false
    await load()
    return true
  }

  async function refreshPortfolios() {
    setPortfolios(await account.listPortfolios())
  }

  async function setup(input: SetupInput) {
    await account.setupAccount(input)
    await signIn(input.email, input.password)
  }

  async function signOut() {
    await account.logout()
    setUser(null); setPortfolios([]); setActiveId(null)
    setAuthNotice(null)
  }

  return <WorkspaceContext.Provider value={{ user, status, loading, error, authNotice, portfolios,
    activePortfolio: portfolios.find((item) => item.id === activeId) ?? null,
    selectPortfolio, savePortfolio, deletePortfolio, refreshPortfolios, signIn, setup, signOut,
    completeMfa: async (code: string) => { await account.completeMfa(code); await load() },
    register: (input: RegistrationInput) => account.registerAccount(input),
    retry: () => { setError(null); setLoading(true); void load() },
  }}>{children}</WorkspaceContext.Provider>
}
