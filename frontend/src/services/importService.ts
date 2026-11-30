import axios from 'axios'
import apiClient from './apiClient'

export type MyInvestorOrderPreviewRow = {
  rowNumber: number
  status: string
  orderDate: string
  isin: string
  estimatedAmount: string | null
  quantity: string | null
  assetId: number | null
  assetName: string | null
  importable: boolean
  alreadyImported: boolean
  message: string | null
}

export type MyInvestorOrderPreview = {
  fileName: string
  totalRows: number
  importableRows: number
  skippedRows: number
  rows: MyInvestorOrderPreviewRow[]
}

export type MyInvestorOrderImportResult = {
  importedRows: number
  skippedRows: number
}

export type TradeRepublicImportPreviewRow = {
  rowNumber: number
  dateTime: string
  name: string
  identifier: string
  quantity: string | null
  unitPrice: string | null
  totalAmount: string | null
  fees: string | null
  taxes: string | null
  assetExists: boolean
  alreadyImported: boolean
  importable: boolean
  message: string | null
}

export type TradeRepublicImportPreview = {
  fileName: string
  sourceRows: number
  purchaseRows: number
  importableRows: number
  alreadyImportedRows: number
  savebackRowsSkipped: number
  migrationRowsSkipped: number
  otherRowsSkipped: number
  rows: TradeRepublicImportPreviewRow[]
}

export type TradeRepublicImportResult = {
  importedRows: number
  createdAssets: number
  skippedRows: number
}

export type AssetType = 'FUND' | 'ETF' | 'STOCK' | 'CRYPTO' | 'OTHER'

export type AssetRequest = {
  name: string
  identifier: string
  assetType: AssetType
  platform: string
  currency: string
}

export async function previewMyInvestorOrders(file: File) {
  const form = new FormData()
  form.append('file', file)
  const response = await apiClient.post<MyInvestorOrderPreview>(
    '/imports/myinvestor/orders/preview',
    form,
  )
  return response.data
}

export async function importMyInvestorOrders(file: File) {
  const form = new FormData()
  form.append('file', file)
  const response = await apiClient.post<MyInvestorOrderImportResult>(
    '/imports/myinvestor/orders',
    form,
  )
  return response.data
}

export async function previewTradeRepublicPurchases(file: File) {
  const form = new FormData()
  form.append('file', file)
  const response = await apiClient.post<TradeRepublicImportPreview>(
    '/imports/trade-republic/btc-gold/preview',
    form,
  )
  return response.data
}

export async function importTradeRepublicPurchases(file: File) {
  const form = new FormData()
  form.append('file', file)
  const response = await apiClient.post<TradeRepublicImportResult>(
    '/imports/trade-republic/btc-gold',
    form,
  )
  return response.data
}

export async function createAssetFromImport(asset: AssetRequest) {
  const response = await apiClient.post('/assets', asset)
  return response.data
}

export function getImportErrorMessage(error: unknown) {
  if (axios.isAxiosError<{ detail?: string; message?: string }>(error)) {
    return error.response?.data?.detail
      ?? error.response?.data?.message
      ?? error.message
  }
  return 'Ha ocurrido un error inesperado.'
}
