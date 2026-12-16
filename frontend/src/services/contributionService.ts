import apiClient from './apiClient'
import type { TransactionPreview } from '../types/portfolio'
import type { ContributionCalendar, ContributionInput, ContributionPurchase, ContributionReminder } from '../types/contributions'
export async function getContributions(month: string, signal?: AbortSignal) {
  return (await apiClient.get<ContributionCalendar>('/contributions', { params: { month }, signal })).data
}
export async function createContribution(input: ContributionInput) { await apiClient.post('/contributions', input) }
export async function deleteContributionPlan(id: number) { await apiClient.delete('/contributions/' + id) }
export async function setContributionActive(id: number, active: boolean) { await apiClient.patch(`/contributions/${id}`, { active }) }
export async function completeContribution(id: number, month: string, transactionId: number, confirmDifference: boolean) {
  await apiClient.put(`/contributions/${id}/months/${month}`, { transactionId, confirmDifference })
}
export async function undoContribution(id: number, month: string) { await apiClient.delete(`/contributions/${id}/months/${month}`) }

export async function getContributionReminder(signal: AbortSignal) {
  return (await apiClient.get<ContributionReminder>('/contributions/reminder', { signal })).data
}

export async function recordPurchase(id: number, month: string, input: ContributionPurchase, preview: boolean) {
  const path = '/contributions/' + id + '/months/' + month + '/purchase'
  return (await apiClient.post<TransactionPreview>(preview ? path + '/preview' : path, input)).data
}
