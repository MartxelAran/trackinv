export type PortfolioGoal = {
  amount: number | null
  date: string | null
  currency: string
  netInvested: number
  estimatedTransactions: boolean
  progressPercent: number | null
  remaining: number | null
  contributionMonths: number | null
  monthlyContribution: number | null
  overdue: boolean
  estimatedMarketValue: number | null
  marketValueComplete: boolean
}

export type AllocationRow = {
  assetId: number
  name: string
  platform: string
  targetPercent: number | null
  currentValue: number | null
  currentPercent: number | null
  deviationPoints: number | null
  targetValue: number | null
  adjustment: number | null
  priceDate: string | null
}

export type Allocation = {
  currency: string
  configured: boolean
  ready: boolean
  totalValue: number | null
  warnings: string[]
  rows: AllocationRow[]
}

export type PortfolioPlan = { goal: PortfolioGoal; allocations: Allocation[] }
export type GoalInput = { amount: string | null; date: string | null; currency: string }
export type AllocationInput = { currency: string; weights: { assetId: number; percent: string }[] }
