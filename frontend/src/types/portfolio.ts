export type AssetType = 'FUND' | 'ETF' | 'STOCK' | 'CRYPTO' | 'OTHER'

export type MarketSymbol = {
  symbol: string
  name: string
  exchange: string
  micCode: string
  currency: string
  instrumentType: string
  country: string
  marketSymbol: string
  suggestedAssetType: AssetType
}

export type Asset = {
  id: number
  name: string
  identifier: string | null
  marketSymbol: string | null
  assetType: AssetType
  platform: string
  currency: string
  createdAt: string
}

export type InvestmentTransactionType = 'BUY' | 'SELL' | 'DIVIDEND' | 'FEE'

// Decimal inputs remain strings so the API receives the exact entered values.
export type TransactionRequest = {
  assetId: number
  type: InvestmentTransactionType
  date: string
  time: string
  quantity: string | null
  unitPrice: string | null
  fees: string | null
  taxes: string | null
  amount: string | null
  notes: string | null
  totalAmountEstimated?: boolean
  dateIsOrderDate?: boolean
}

export type TransactionPreview = Omit<InvestmentTransaction, 'id' | 'quantity' | 'unitPrice' | 'fees' | 'taxes' | 'totalAmount'> & {
  quantity: string | null
  unitPrice: string | null
  fees: string
  taxes: string
  totalAmount: string
}

export type InvestmentTransaction = {
  id: number
  assetId: number
  assetName: string
  type: InvestmentTransactionType
  date: string
  time: string
  quantity: number | null
  unitPrice: number | null
  fees: number
  taxes: number
  totalAmount: number
  totalAmountEstimated: boolean
  dateIsOrderDate: boolean
  notes: string | null
}

export type PortfolioPosition = {
  assetId: number
  assetName: string
  platform: string
  currency: string
  quantity: number
  purchases: number
  saleProceeds: number
  netInvested: number
  quantityComplete: boolean
  estimatedAmountsIncluded: boolean
}

export type PortfolioSummary = {
  positions: PortfolioPosition[]
  totalsByCurrency: { currency: string; purchases: number; saleProceeds: number; netInvested: number }[]
}

export type PortfolioAnalysis = {
  currencies: {
    currency: string
    marketValue: number
    purchases: number
    saleProceeds: number
    dividends: number
    fees: number
    gainLoss: number
    simpleReturnPercent: number | null
    valuedPositions: number
    unvaluedPositions: number
    estimatedAmountsIncluded: boolean
    quantitiesComplete: boolean
  }[]
  positions: {
    assetId: number
    assetName: string
    assetType: string
    platform: string
    currency: string
    quantity: number
    estimatedUnitPrice: number | null
    marketValue: number
    purchases: number
    saleProceeds: number
    dividends: number
    fees: number
    gainLoss: number
    valued: boolean
    estimatedAmountsIncluded: boolean
    quantityComplete: boolean
  }[]
  byAssetType: { currency: string; category: string; marketValue: number; portfolioWeightPercent: number }[]
  byPlatform: { currency: string; category: string; marketValue: number; portfolioWeightPercent: number }[]
}

export type MarketHistory = {
  warnings: string[]
  marketSymbol: string
  marketName: string
  exchange: string
  sourceCurrency: string
  currency: string
  prices: { date: string; close: number }[]
  latestDate: string | null
  latestClose: number | null
  dailyChange: number | null
  dailyChangePercent: number | null
}
