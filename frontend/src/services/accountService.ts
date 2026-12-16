import apiClient from './apiClient'
import type { AccountStatus, Portfolio, PortfolioInput, SetupInput, User, RegistrationInput } from '../types/workspace'

export async function accountStatus() { return (await apiClient.get<AccountStatus>('/auth/status')).data }
export async function currentUser() { return (await apiClient.get<User>('/auth/me')).data }
export async function listPortfolios() { return (await apiClient.get<Portfolio[]>('/portfolios')).data }
export async function savePortfolio(input: PortfolioInput, id?: number) {
  return (id ? await apiClient.put<Portfolio>(`/portfolios/${id}`, input) : await apiClient.post<Portfolio>('/portfolios', input)).data
}
export async function deletePortfolio(id: number) { await apiClient.delete(`/portfolios/${id}`) }
export function selectApiPortfolio(id: number | null) {
  if (id === null) delete apiClient.defaults.headers.common['X-Portfolio-Id']
  else apiClient.defaults.headers.common['X-Portfolio-Id'] = String(id)
}
export async function refreshCsrf() {
  const { data } = await apiClient.get<{ headerName: string; token: string }>('/auth/csrf')
  apiClient.defaults.headers.common[data.headerName] = data.token
}
export async function login(email: string, password: string) {
  await refreshCsrf()
  const response = await apiClient.post('/auth/login', new URLSearchParams({ username: email.trim().toLowerCase(), password }))
  await refreshCsrf()
  return response.status !== 202
}
export async function completeMfa(code: string) {
  await refreshCsrf()
  await apiClient.post('/auth/mfa/challenge', { code })
  await refreshCsrf()
}
export async function setupAccount(input: SetupInput) {
  await refreshCsrf()
  await apiClient.post<User>('/auth/setup', input)
}
export async function registerAccount(input: RegistrationInput) {
  await refreshCsrf()
  await apiClient.post<User>('/auth/register', input)
}
export async function logout() {
  await apiClient.post('/auth/logout')
  selectApiPortfolio(null)
  delete apiClient.defaults.headers.common['X-XSRF-TOKEN']
}
