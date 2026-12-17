import apiClient from './apiClient'
import type { BalanceUpdate, CashAccount, NewCashAccount, WealthOverview } from '../types/wealth'

export async function getWealth(signal: AbortSignal) {
  return (await apiClient.get<WealthOverview>('/wealth', { signal })).data
}

export async function getCashAccounts(signal: AbortSignal) {
  return (await apiClient.get<CashAccount[]>('/wealth/accounts', { signal })).data
}

export async function createCashAccount(input: NewCashAccount) {
  return (await apiClient.post<CashAccount>('/wealth/accounts', input)).data
}

export async function saveCashBalances(date: string, balances: BalanceUpdate[]) {
  await apiClient.put('/wealth/balances', { date, balances })
}
