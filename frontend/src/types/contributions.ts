export type Contribution = {
  id: number; ready: boolean; assetId: number | null; name: string; currency: string; amount: number; startDate: string; endDate: string | null
  active: boolean; dueDate: string | null; status: 'COMPLETED' | 'PENDING' | 'OVERDUE' | 'PAUSED' | 'OUTSIDE_PERIOD'
  transactionId: number | null; actualAmount: number | null; difference: number | null
}
export type ContributionCalendar = { month: string; plans: Contribution[]; totals: { currency: string; planned: number; completed: number; pending: number }[] }
export type ContributionInput = { assetId: number | null; name: string; amount: string; currency: string; startDate: string; endDate: string | null }

export type ContributionReminder = { count: number; oldestDueDate: string | null; name: string | null }
export type ContributionPurchase = {
  assetId: number; date: string; time: string; amount: string; fees: string; taxes: string
  quantity: string | null; unitPrice: string | null; confirmDifference: boolean
}
