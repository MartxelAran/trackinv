import apiClient from './apiClient'
export type MarketStatus = {
  assetId: number; name: string; platform: string; marketSymbol: string | null
  status: 'CURRENT' | 'STALE' | 'ERROR' | 'NOT_FETCHED' | 'NO_REFERENCE'
  priceDate: string | null; sourceCurrency: string | null; lastAttempt: string | null; fetchedAt: string | null
  lastError: string | null; warnings: string[]
}
export async function getMarketStatus(signal?: AbortSignal) { return (await apiClient.get<MarketStatus[]>('/market-data/status', { signal })).data }
export async function checkAssetMarketStatus(id: number) { await apiClient.post(`/market-data/status/${id}/check`) }
