import apiClient from './apiClient'
import type { Asset, InvestmentTransaction, MarketHistory, PortfolioAnalysis, PortfolioSummary } from '../types/portfolio'

export type AssetUpdate = Pick<Asset, 'name' | 'identifier' | 'assetType' | 'platform' | 'currency' | 'marketSymbol'>

export async function getAssets() {
  const response = await apiClient.get<Asset[]>('/assets')
  return response.data
}

export async function getTransactions() {
  const response = await apiClient.get<InvestmentTransaction[]>('/transactions')
  return response.data
}

export async function getTransactionsByAsset(assetId: number) {
  const response = await apiClient.get<InvestmentTransaction[]>(`/transactions/asset/${assetId}`)
  return response.data
}

export async function getPortfolioSummary() {
  const response = await apiClient.get<PortfolioSummary>('/portfolio/summary')
  return response.data
}

export async function getPortfolioAnalysis() {
  const response = await apiClient.get<PortfolioAnalysis>('/portfolio/analysis')
  return response.data
}

export async function updateAsset(assetId: number, asset: AssetUpdate) {
  const response = await apiClient.put<Asset>(`/assets/${assetId}`, asset)
  return response.data
}

export async function getMarketHistory(assetId: number, currency: string) {
  const response = await apiClient.get<MarketHistory>(`/market-data/assets/${assetId}/history`, { params: { currency } })
  return response.data
}
