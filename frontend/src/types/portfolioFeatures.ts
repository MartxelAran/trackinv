export type EvolutionPoint = { date: string; netInvested: number; marketValue: number | null; gainLoss: number | null; dividends: number; fees: number; unvaluedPositions: number; estimatedAmountsIncluded: boolean; quantitiesComplete: boolean }
export type EvolutionSeries = { currency: string; points: EvolutionPoint[] }
export type PortfolioEvolution = { from: string; to: string; currencies: EvolutionSeries[]; warnings: string[] }
export type BackupPreview = { digest: string; name: string; assets: number; transactions: number; contributions: number; completions: number; watchlist: number; restoredPortfolioId: number | null; warnings: string[] }
export type BackupRestored = { portfolioId: number; name: string; alreadyRestored: boolean }
export type WatchlistInput = { name: string; symbol: string; currency: string; notes: string }
export type WatchlistItem = WatchlistInput & { id: number; priceDate: string | null; latestClose: number | null; priceCurrency: string; warning: string | null; createdAt: string }
