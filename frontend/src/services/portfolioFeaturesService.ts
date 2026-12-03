import axios from 'axios'
import apiClient from './apiClient'
import type { BackupPreview, BackupRestored, PortfolioEvolution, WatchlistInput, WatchlistItem } from '../types/portfolioFeatures'
import type { MarketHistory } from '../types/portfolio'

export async function getEvolution(from: string, to: string, signal?: AbortSignal) {
  return (await apiClient.get<PortfolioEvolution>('/portfolio/evolution', { params: { from: from || undefined, to: to || undefined }, signal })).data
}
export async function downloadPortfolio(kind: 'json' | 'assets' | 'transactions') {
  try {
    const response = await apiClient.get<Blob>(`/portfolio/backup${kind === 'json' ? '' : `/${kind}.csv`}`, { responseType: 'blob' })
    const url = URL.createObjectURL(response.data)
    const link = document.createElement('a')
    link.href = url; link.download = `trackinv-${kind === 'json' ? 'copia' : kind === 'assets' ? 'activos' : 'operaciones'}-${new Date().toISOString().slice(0, 10)}.${kind === 'json' ? 'json' : 'csv'}`
    document.body.append(link); link.click(); link.remove()
    setTimeout(() => URL.revokeObjectURL(url), 1000)
  } catch (error) {
    if (axios.isAxiosError(error) && error.response?.data instanceof Blob) {
      try { error.response.data = JSON.parse(await error.response.data.text()) } catch { /* Keep the original error when the server did not return JSON. */ }
    }
    throw error
  }
}
export async function previewBackup(file: File, signal?: AbortSignal) {
  const body = new FormData(); body.append('file', file)
  return (await apiClient.post<BackupPreview>('/portfolio/backup/preview', body, { signal })).data
}
export async function restoreBackup(file: File, digest: string) {
  const body = new FormData(); body.append('file', file); body.append('digest', digest)
  return (await apiClient.post<BackupRestored>('/portfolio/backup/restore', body)).data
}
export async function getWatchlist(signal?: AbortSignal) { return (await apiClient.get<WatchlistItem[]>('/watchlist', { signal })).data }
export async function addWatchlist(input: WatchlistInput) { return (await apiClient.post<WatchlistItem>('/watchlist', input)).data }
export async function deleteWatchlist(id: number) { await apiClient.delete(`/watchlist/${id}`) }
export async function getWatchlistHistory(id: number, signal?: AbortSignal) { return (await apiClient.post<MarketHistory>(`/watchlist/${id}/history`, null, { signal })).data }
