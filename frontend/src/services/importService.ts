import axios from 'axios'
import apiClient from './apiClient'
import type { Asset } from '../types/portfolio'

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

export type InversisRow = {
  rowNumber: number
  operationId: string
  operation: string
  date: string | null
  settlementDate: string | null
  isin: string
  name: string
  currency: string
  quantity: string | null
  unitPrice: string | null
  totalAmount: string | null
  calculatedAmount: string | null
  difference: string | null
  assetId: number | null
  status: 'READY' | 'POSSIBLE_DUPLICATE' | 'ALREADY_IMPORTED' | 'ERROR' | 'UNSUPPORTED' | 'REPEATED_IN_FILE'
  message: string | null
  warning: string | null
  matches: { transactionId: number; date: string; quantity: string | null; totalAmount: string; estimated: boolean; orderDate: boolean }[]
}

export type InversisPreview = {
  fileName: string
  totalRows: number
  readyRows: number
  possibleDuplicateRows: number
  alreadyImportedRows: number
  invalidRows: number
  unsupportedRows: number
  newAssets: number
  rows: InversisRow[]
}

export async function previewInversis(file: File) {
  const form = new FormData()
  form.append('file', file)
  return (await apiClient.post<InversisPreview>('/imports/inversis/myinvestor/preview', form)).data
}

export async function importInversis(file: File, confirmedOperationIds: string[], acceptAmountDifferences: boolean) {
  const form = new FormData()
  form.append('file', file)
  form.append('acceptAmountDifferences', String(acceptAmountDifferences))
  confirmedOperationIds.forEach((id) => form.append('confirmedOperationIds', id))
  return (await apiClient.post<{ importedRows: number; createdAssets: number; skippedRows: number }>('/imports/inversis/myinvestor', form)).data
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
  assetType: AssetType | null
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
  marketSymbol?: string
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
    '/imports/trade-republic/purchases/preview',
    form,
  )
  return response.data
}

export async function importTradeRepublicPurchases(file: File) {
  const form = new FormData()
  form.append('file', file)
  const response = await apiClient.post<TradeRepublicImportResult>(
    '/imports/trade-republic/purchases',
    form,
  )
  return response.data
}

export async function createAssetFromImport(asset: AssetRequest) {
  const response = await apiClient.post<Asset>('/assets', asset)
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
