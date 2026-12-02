import apiClient from './apiClient'
import type { InvestmentTransaction, TransactionPreview, TransactionRequest } from '../types/portfolio'
export type EditDetails = { transaction: TransactionPreview; grossAmount: string | null }
export type EditPreview = { before: TransactionPreview; after: TransactionPreview; amountDifference: string; amountChanged: boolean }
export async function getTransactionDetails(id: number, signal?: AbortSignal) {
  return (await apiClient.get<EditDetails>(`/transactions/${id}/details`, { signal })).data
}
export async function previewTransactionEdit(id: number, input: TransactionRequest) {
  return (await apiClient.post<EditPreview>(`/transactions/${id}/preview`, input)).data
}
export async function updateTransaction(id: number, input: TransactionRequest) {
  return (await apiClient.put<InvestmentTransaction>(`/transactions/${id}`, input)).data
}
export async function deleteTransaction(id: number) { await apiClient.delete(`/transactions/${id}`) }
export function transactionError(message: string) {
  return message.startsWith('A sale cannot exceed') ? 'Este cambio dejaría una venta sin unidades suficientes en su fecha. Revisa las compras y ventas posteriores.'
    : message.includes('historical trade quantities are missing') ? 'Faltan cantidades en el historial. Completa las operaciones incompletas antes de modificar una venta.' : message
}
