import apiClient from './apiClient'
import type { Asset, InvestmentTransaction, MarketHistory, MarketSymbol, PortfolioAnalysis, PortfolioSummary, TransactionPreview, TransactionRequest } from '../types/portfolio'

export type AssetUpdate = Pick<Asset, 'name' | 'identifier' | 'assetType' | 'platform' | 'currency' | 'marketSymbol'>

export async function getAssets() {
  const response = await apiClient.get<Asset[]>('/assets')
  return response.data
}

export async function searchMarketSymbols(query: string, signal?: AbortSignal) {
  const response = await apiClient.get<MarketSymbol[]>('/market-data/symbols', { params: { query }, signal })
  return response.data
}

export async function checkMarketReference(symbol: string, currency: string, signal?: AbortSignal) {
  const response = await apiClient.get<{ marketSymbol: string; currency: string; latestDate: string; warnings: string[] }>(
    '/market-data/symbols/check', { params: { symbol, currency }, signal },
  )
  return response.data
}

export async function getTransactions() {
  const response = await apiClient.get<InvestmentTransaction[]>('/transactions')
  return response.data
}

export async function previewTransaction(transaction: TransactionRequest) {
  const response = await apiClient.post<TransactionPreview>('/transactions/preview', transaction)
  return response.data
}

export async function createTransaction(transaction: TransactionRequest) {
  const response = await apiClient.post<InvestmentTransaction>('/transactions', transaction)
  return response.data
}

export async function getTransactionsByAsset(assetId: number, signal?: AbortSignal) {
  const response = await apiClient.get<InvestmentTransaction[]>(`/transactions/asset/${assetId}`, { signal })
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

export async function getMarketHistory(assetId: number, currency: string, signal?: AbortSignal) {
  const response = await apiClient.get<MarketHistory>(`/market-data/assets/${assetId}/history`, { params: { currency }, signal })
  return response.data
}
