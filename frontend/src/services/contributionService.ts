import apiClient from './apiClient'
import type { ContributionCalendar, ContributionInput } from '../types/contributions'
export async function getContributions(month: string, signal?: AbortSignal) {
  return (await apiClient.get<ContributionCalendar>('/contributions', { params: { month }, signal })).data
}
export async function createContribution(input: ContributionInput) { await apiClient.post('/contributions', input) }
export async function setContributionActive(id: number, active: boolean) { await apiClient.patch(`/contributions/${id}`, { active }) }
export async function completeContribution(id: number, month: string, transactionId: number, confirmDifference: boolean) {
  await apiClient.put(`/contributions/${id}/months/${month}`, { transactionId, confirmDifference })
}
export async function undoContribution(id: number, month: string) { await apiClient.delete(`/contributions/${id}/months/${month}`) }
