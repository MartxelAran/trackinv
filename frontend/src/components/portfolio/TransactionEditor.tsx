import CalendarField from '../CalendarField'
import { useEffect, useId, useRef, useState } from 'react'
import type { FormEvent } from 'react'
import { LoaderCircle, X } from 'lucide-react'
import type { Asset, InvestmentTransaction, TransactionRequest } from '../../types/portfolio'
import { deleteTransaction, getTransactionDetails, previewTransactionEdit, transactionError, updateTransaction } from '../../services/transactionEditService'
import type { EditDetails, EditPreview } from '../../services/transactionEditService'
import { getImportErrorMessage } from '../../services/importService'

const field = 'mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm focus:border-emerald-500 focus:outline-none focus:ring-2 focus:ring-emerald-100'
const decimal = (value: string) => value.trim().replace(',', '.') || null
const display = (value: string, currency: string) => `${value.replace('.', ',')} ${currency}`
const typeNames = { BUY: 'Compra', SELL: 'Venta', DIVIDEND: 'Dividendo', FEE: 'Comisión' }

export default function TransactionEditor({ id, mode, assets, onClose, onSaved, onDeleted }: {
  id: number; mode: 'EDIT' | 'DELETE'; assets: Asset[]; onClose: () => void
  onSaved: (transaction: InvestmentTransaction) => void; onDeleted: (id: number) => void
}) {
  const dialog = useRef<HTMLDialogElement>(null)
  const titleId = useId()
  const pending = useRef(false)
  const [details, setDetails] = useState<EditDetails | null>(null)
  const [form, setForm] = useState<TransactionRequest | null>(null)
  const [review, setReview] = useState<{ input: TransactionRequest; result: EditPreview } | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)
  const [confirmed, setConfirmed] = useState(false)
  useEffect(() => {
    dialog.current?.showModal()
    const request = new AbortController()
    getTransactionDetails(id, request.signal).then(result => {
      if (request.signal.aborted) return
      setDetails(result)
      const row = result.transaction
      setForm({ assetId: row.assetId, type: row.type, date: row.date, time: row.time, quantity: row.quantity,
        unitPrice: row.unitPrice, amount: result.grossAmount, fees: row.type === 'FEE' ? null : row.fees,
        taxes: row.type === 'FEE' ? null : row.taxes, notes: row.notes, totalAmountEstimated: row.totalAmountEstimated, dateIsOrderDate: row.dateIsOrderDate })
    }).catch(failure => { if (!request.signal.aborted) setError(getImportErrorMessage(failure)) })
    return () => request.abort()
  }, [id])
  const currency = assets.find(asset => asset.id === form?.assetId)?.currency ?? ''
  const originalCurrency = assets.find(asset => asset.id === details?.transaction.assetId)?.currency ?? ''
  const trade = form?.type === 'BUY' || form?.type === 'SELL'
  const fee = form?.type === 'FEE'
  function change<K extends keyof TransactionRequest>(key: K, value: TransactionRequest[K]) {
    setForm(current => current ? { ...current, [key]: value } : current); setError(null)
  }
  async function prepare(event: FormEvent) {
    event.preventDefault()
    if (!form || pending.current) return
    pending.current = true; setBusy(true); setError(null)
    const input = { ...form, quantity: trade ? decimal(form.quantity ?? '') : null, unitPrice: trade ? decimal(form.unitPrice ?? '') : null,
      fees: fee ? null : decimal(form.fees ?? ''), taxes: fee ? null : decimal(form.taxes ?? ''),
      amount: trade ? null : decimal(form.amount ?? ''), notes: form.notes?.trim() || null }
    try { setReview({ input, result: await previewTransactionEdit(id, input) }); setConfirmed(false) }
    catch (failure) { setError(transactionError(getImportErrorMessage(failure))) }
    finally { pending.current = false; setBusy(false) }
  }
  async function confirm() {
    if (!confirmed || pending.current || mode === 'EDIT' && !review) return
    pending.current = true; setBusy(true); setError(null)
    try {
      if (mode === 'DELETE') { await deleteTransaction(id); onDeleted(id) }
      else if (review) onSaved(await updateTransaction(id, review.input))
    } catch (failure) { setError(transactionError(getImportErrorMessage(failure))) }
    finally { pending.current = false; setBusy(false) }
  }
  function numeric(label: string, key: 'quantity' | 'unitPrice' | 'fees' | 'taxes' | 'amount', required = false) {
    return <label className="text-xs font-medium text-slate-600">{label}<input required={required} inputMode="decimal" pattern={key === 'quantity' || key === 'unitPrice' ? '[0-9]+([.,][0-9]{1,8})?' : '[0-9]+([.,][0-9]{1,2})?'} value={form?.[key] ?? ''} onChange={event => change(key, event.target.value)} className={field} /></label>
  }
  return <dialog ref={dialog} aria-labelledby={titleId} onCancel={event => { event.preventDefault(); if (!busy) onClose() }} className="fixed inset-0 m-auto max-h-[90vh] w-[calc(100%-2rem)] max-w-3xl overflow-y-auto surface p-0 text-slate-900 shadow-xl backdrop:bg-slate-950/50">
    <div className="flex items-center justify-between border-b border-slate-100 p-5"><h2 id={titleId} className="text-lg font-semibold">{mode === 'DELETE' ? 'Eliminar operación' : review ? 'Revisar cambios' : 'Editar operación'} #{id}</h2><button disabled={busy} onClick={onClose} aria-label="Cerrar edición de operación" className="rounded-lg p-2 text-slate-500 hover:bg-slate-50"><X size={18} /></button></div>
    <div className="space-y-4 p-5 sm:p-6">
      {error && <p role="alert" className="rounded-lg bg-red-50 p-3 text-sm text-red-800">{error}</p>}
      {!details && !error && <p className="flex items-center gap-2 text-sm text-slate-500"><LoaderCircle size={16} className="animate-spin" />Cargando valores exactos…</p>}
      {details && mode === 'DELETE' && <><p className="font-medium">{details.transaction.assetName} · {details.transaction.date.split('-').reverse().join('/')}</p><p className="text-sm text-slate-600">{typeNames[details.transaction.type]} · {display(details.transaction.totalAmount, originalCurrency)}</p><p className="rounded-lg bg-amber-50 p-3 text-sm leading-6 text-amber-900">La operación se eliminará del historial y se recalcularán las posiciones. Si está vinculada a una aportación, esta volverá a estar pendiente. El borrado se bloqueará si deja ventas sin unidades suficientes.</p></>}
      {review && mode === 'EDIT' && <><p className="text-sm text-slate-500">Los cambios todavía no se han guardado.</p><dl className="grid gap-4 rounded-xl bg-slate-50 p-4 sm:grid-cols-2"><div><dt className="text-xs text-slate-500">Activo y operación</dt><dd className="mt-1 text-sm font-medium">{review.result.after.assetName} · {review.result.after.type}</dd></div><div><dt className="text-xs text-slate-500">Fecha y hora</dt><dd className="mt-1 text-sm">{review.result.after.date} · {review.result.after.time}</dd></div><div><dt className="text-xs text-slate-500">Importe anterior</dt><dd className="mt-1 font-semibold">{display(review.result.before.totalAmount, originalCurrency)}</dd></div><div><dt className="text-xs text-slate-500">Importe después del cambio</dt><dd className="mt-1 font-semibold">{display(review.result.after.totalAmount, currency)}</dd></div><div><dt className="text-xs text-slate-500">Unidades</dt><dd>{review.result.after.quantity ?? '—'}</dd></div><div><dt className="text-xs text-slate-500">Precio unitario</dt><dd>{review.result.after.unitPrice ?? '—'}</dd></div></dl>
        {review.result.amountChanged && <p className="rounded-lg bg-amber-50 p-3 text-sm text-amber-900">El importe cambia: se ha recalculado con los nuevos datos. {currency === originalCurrency ? `Diferencia: ${display(review.result.amountDifference, currency)}.` : 'Las divisas son distintas; los importes no son comparables.'}</p>}
        <dl className="grid gap-3 text-sm sm:grid-cols-2"><div><dt className="text-xs text-slate-500">Comisiones</dt><dd>{display(review.result.after.fees, currency)}</dd></div><div><dt className="text-xs text-slate-500">Impuestos</dt><dd>{display(review.result.after.taxes, currency)}</dd></div><div className="sm:col-span-2"><dt className="text-xs text-slate-500">Notas</dt><dd className="mt-1 whitespace-pre-wrap break-words">{review.result.after.notes || 'Sin notas'}</dd></div><div><dt className="text-xs text-slate-500">Importe</dt><dd>{review.result.after.totalAmountEstimated ? 'Estimado' : 'Informado, sin marca de estimación'}</dd></div><div><dt className="text-xs text-slate-500">Fecha</dt><dd>{review.result.after.dateIsOrderDate ? 'Fecha de orden' : 'Fecha de ejecución'}</dd></div></dl>
        <p className="text-xs text-slate-500">Los cambios económicos o de fecha desvinculan la compra de cualquier aportación completada. Podrás volver a vincularla tras revisarla.</p>
      </>}
      {details && mode === 'EDIT' && !review && form && <form onSubmit={prepare}><fieldset disabled={busy} className="grid gap-4 sm:grid-cols-2 disabled:opacity-60">
        <p className="text-xs leading-5 text-slate-500 sm:col-span-2">Si solo corriges notas o fechas, conservamos el neto original importado. Cambiar unidades, precio o gastos recalcula el importe. Completa las unidades y el precio de las operaciones incompletas antes de guardar.</p>
        <label className="text-xs font-medium text-slate-600">Activo<select value={form.assetId} onChange={event => change('assetId', Number(event.target.value))} className={field}>{assets.map(asset => <option key={asset.id} value={asset.id}>{asset.name} · {asset.platform} · {asset.currency}</option>)}</select></label>
        <label className="text-xs font-medium text-slate-600">Tipo<select value={form.type} onChange={event => { change('type', event.target.value as TransactionRequest['type']); change('amount', null); change('quantity', null); change('unitPrice', null); change('fees', null); change('taxes', null) }} className={field}><option value="BUY">Compra</option><option value="SELL">Venta</option><option value="DIVIDEND">Dividendo</option><option value="FEE">Comisión</option></select></label>
        <CalendarField label="Fecha" labelClassName="text-xs font-medium text-slate-600" required value={form.date} onChange={value => change('date', value)} className={field} /><label className="text-xs font-medium text-slate-600">Hora<input required type="time" step="1" value={form.time} onChange={event => change('time', event.target.value)} className={field} /></label>
        {trade ? <>{numeric('Unidades', 'quantity', true)}{numeric('Precio de ejecución', 'unitPrice', true)}</> : numeric(fee ? 'Importe de la comisión' : 'Dividendo bruto', 'amount', true)}
        {!fee && <>{numeric('Comisiones', 'fees')}{numeric('Impuestos', 'taxes')}</>}
        <label className="text-xs font-medium text-slate-600 sm:col-span-2">Notas<textarea maxLength={1000} rows={3} value={form.notes ?? ''} onChange={event => change('notes', event.target.value)} className={field} /></label>
        <label className="flex items-start gap-2 text-xs text-slate-600"><input type="checkbox" checked={form.totalAmountEstimated ?? false} onChange={event => change('totalAmountEstimated', event.target.checked)} />El importe sigue siendo estimado</label><label className="flex items-start gap-2 text-xs text-slate-600"><input type="checkbox" checked={form.dateIsOrderDate ?? false} onChange={event => change('dateIsOrderDate', event.target.checked)} />La fecha corresponde a la orden, no a la ejecución</label>
        <p className="text-xs text-slate-500 sm:col-span-2">Retira estas marcas solo después de comprobar el importe y la fecha ejecutados en tu justificante.</p>
        <button type="submit" className="justify-self-end rounded-lg bg-slate-900 px-4 py-2 text-sm font-semibold text-white sm:col-span-2">{busy ? 'Validando…' : 'Revisar cambios'}</button>
      </fieldset></form>}
      {details && (mode === 'DELETE' || review) && <><label className="flex items-start gap-2 text-sm text-slate-700"><input type="checkbox" disabled={busy} checked={confirmed} onChange={event => setConfirmed(event.target.checked)} className="mt-1" />{mode === 'DELETE' ? 'He revisado la operación y confirmo su eliminación.' : 'He revisado los datos y confirmo los cambios.'}</label><div className="flex justify-end gap-2">{review && <button disabled={busy} onClick={() => { setReview(null); setConfirmed(false); setError(null) }} className="rounded-lg border border-slate-200 px-3 py-2 text-sm">Volver a editar</button>}<button disabled={busy || !confirmed} onClick={() => void confirm()} className={`rounded-lg px-4 py-2 text-sm font-semibold text-white disabled:opacity-40 ${mode === 'DELETE' ? 'bg-red-600' : 'bg-emerald-600'}`}>{busy ? 'Guardando…' : mode === 'DELETE' ? 'Eliminar definitivamente' : 'Guardar cambios'}</button></div></>}
    </div>
  </dialog>
}
