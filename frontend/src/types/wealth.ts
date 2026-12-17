export type AccountKind = 'BANK' | 'BROKER'

export interface CashBalance {
  date: string
  amount: number
}

export interface CashAccount {
  id: number
  institution: string
  name: string
  currency: string
  kind: AccountKind
  history: CashBalance[]
}

export interface NewCashAccount {
  institution: string
  name: string
  currency: string
  kind: AccountKind
  date: string
  amount: string
}

export interface BalanceUpdate {
  accountId: number
  amount: string
}

export interface WealthPoint {
  date: string
  total: number | null
  cash: number | null
  investments: number | null
  unvaluedPositions: number
  missingAccounts: number
  updatedAccounts: { name: string; institution: string }[]
  oldestBalanceDate: string | null
}

export interface CurrencyWealth {
  currency: string
  knownTotal: number
  cash: number
  investments: number
  unvaluedPositions: number
  cashPercent: number
  institutions: { name: string; kind: AccountKind; amount: number }[]
  portfolios: { id: number; name: string; amount: number; unvaluedPositions: number }[]
  history: WealthPoint[]
  change: { from: string; amount: number } | null
}

export interface WealthOverview {
  currencies: CurrencyWealth[]
  warnings: string[]
}
