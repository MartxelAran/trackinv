import apiClient from './apiClient'
import type { AllocationInput, GoalInput, PortfolioPlan } from '../types/planning'

export async function getPortfolioPlan(signal?: AbortSignal) {
  return (await apiClient.get<PortfolioPlan>('/portfolio/plan', { signal })).data
}
export async function savePortfolioGoal(input: GoalInput) {
  await apiClient.put('/portfolio/plan/goal', input)
}
export async function savePortfolioAllocation(input: AllocationInput) {
  await apiClient.put('/portfolio/plan/allocation', input)
}
