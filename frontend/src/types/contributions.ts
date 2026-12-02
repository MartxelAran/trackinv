export type Contribution = {
  id: number; name: string; currency: string; amount: number; startDate: string; endDate: string | null
  active: boolean; dueDate: string | null; status: 'COMPLETED' | 'PENDING' | 'OVERDUE' | 'PAUSED' | 'OUTSIDE_PERIOD'
  transactionId: number | null; actualAmount: number | null; difference: number | null
}
export type ContributionCalendar = { month: string; plans: Contribution[]; totals: { currency: string; planned: number; completed: number; pending: number }[] }
export type ContributionInput = { name: string; amount: string; currency: string; startDate: string; endDate: string | null }
