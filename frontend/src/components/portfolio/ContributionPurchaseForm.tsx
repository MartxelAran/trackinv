import { useState } from 'react'
import type { FormEvent } from 'react'
import { Link } from 'react-router-dom'
import CalendarField from '../CalendarField'
import { recordPurchase } from '../../services/contributionService'
import { getImportErrorMessage } from '../../services/importService'
import type { Contribution } from '../../types/contributions'
import type { Asset, TransactionPreview } from '../../types/portfolio'
import { localToday } from '../../utils/dates'

const field = 'mt-1 block w-full min-w-0 rounded-lg border border-slate-300 bg-white p-2 text-sm'
const decimal = (value: string) => value.replace(',', '.')
const display = (value: string | null) => value?.replace('.', ',')

type Props = { plan: Contribution; month: string; assets: Asset[]; onSaved: () => void }

export default function ContributionPurchaseForm({ plan, month, assets, onSaved }: Props) {
  const [assetId, setAssetId] = useState(String(plan.assetId ?? ''))
  const [date, setDate] = useState(plan.dueDate ?? '')
  const [time, setTime] = useState('00:00')
  const [amount, setAmount] = useState(String(plan.amount).replace('.', ','))
  const [fees, setFees] = useState('')
  const [taxes, setTaxes] = useState('')
  const [byPrice, setByPrice] = useState(true)
  const [value, setValue] = useState('')
  const [preview, setPreview] = useState<TransactionPreview | null>(null)
  const [confirmed, setConfirmed] = useState(false)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const end = new Date(month + '-01T00:00:00Z')
  end.setUTCMonth(end.getUTCMonth() + 1, 0)
  const lastDay = end.toISOString().slice(0, 10)
  const different = preview && Number(preview.totalAmount) !== plan.amount

  async function submit(event: FormEvent) {
    event.preventDefault()
    if (busy) return
    setBusy(true)
    setError(null)
    try {
      const result = await recordPurchase(plan.id, month, {
        assetId: Number(assetId), date, time, amount: decimal(amount),
        unitPrice: byPrice ? decimal(value) : null, quantity: byPrice ? null : decimal(value),
        fees: decimal(fees || '0'), taxes: decimal(taxes || '0'), confirmDifference: confirmed,
      }, !preview)
      if (preview) onSaved()
      else setPreview(result)
    } catch (failure) {
      setError(getImportErrorMessage(failure))
    } finally { setBusy(false) }
  }

  if (!assets.length) return <p className="text-sm">Necesitas un activo en {plan.currency}. <Link className="underline" to="/import">Añadir activo</Link></p>
  return <form onSubmit={submit} className="space-y-4 rounded-xl bg-slate-50 p-4 text-sm text-slate-700">
    <p>Comprueba el justificante del bróker. Si ya importaste la operación, usa «Usar compra existente» para evitar duplicarla.</p>
    <fieldset disabled={busy || !!preview} className="grid min-w-0 gap-3 sm:grid-cols-2">
      <label className="min-w-0 sm:col-span-2">Activo
        <select required disabled={!!plan.assetId} className={field} value={assetId} onChange={event => setAssetId(event.target.value)}>
          <option value="">Selecciona el activo</option>
          {assets.map(asset => <option key={asset.id} value={asset.id}>{asset.name} · {asset.platform}</option>)}
        </select>
      </label>
      <CalendarField label="Fecha de ejecución" className={field} required value={date} onChange={setDate}
        min={month + '-01'} max={lastDay < localToday() ? lastDay : localToday()} />
      <label>Hora de ejecución<input required className={field} type="time" value={time} onChange={event => setTime(event.target.value)} /></label>
      <label>Total pagado con gastos ({plan.currency})
        <input required inputMode="decimal" pattern="[0-9]+([.,][0-9]{1,2})?" className={field} value={amount} onChange={event => setAmount(event.target.value)} />
      </label>
      <label>Dato del justificante
        <select className={field} value={byPrice ? 'price' : 'quantity'} onChange={event => { setByPrice(event.target.value === 'price'); setValue('') }}>
          <option value="price">Precio por unidad</option><option value="quantity">Unidades compradas</option>
        </select>
      </label>
      <label className="sm:col-span-2">{byPrice ? 'Precio por unidad (' + plan.currency + ')' : 'Unidades compradas'}
        <input required inputMode="decimal" pattern="[0-9]+([.,][0-9]{1,8})?" className={field} value={value} onChange={event => setValue(event.target.value)} />
      </label>
      <label>Comisiones<input inputMode="decimal" pattern="[0-9]+([.,][0-9]{1,2})?" placeholder="0" className={field} value={fees} onChange={event => setFees(event.target.value)} /></label>
      <label>Impuestos<input inputMode="decimal" pattern="[0-9]+([.,][0-9]{1,2})?" placeholder="0" className={field} value={taxes} onChange={event => setTaxes(event.target.value)} /></label>
    </fieldset>
    {preview && <div role="status" className="space-y-2 rounded-lg bg-white p-3">
      <p className="font-semibold">{preview.assetName} · Total {display(preview.totalAmount)} {plan.currency}</p>
      <p>{display(preview.quantity)} unidades a {display(preview.unitPrice)} {plan.currency} por unidad.</p>
      <p>{byPrice ? 'Unidades calculadas' : 'Precio calculado'} a partir del importe sin gastos.</p>
      {different && <label className="block text-amber-900"><input required type="checkbox" checked={confirmed} onChange={event => setConfirmed(event.target.checked)} /> Acepto que el total difiere del importe previsto.</label>}
    </div>}
    {error && <p role="alert" className="text-red-700">{error}</p>}
    <div className="flex flex-wrap gap-3">
      {preview && <button type="button" disabled={busy} onClick={() => { setPreview(null); setConfirmed(false); setError(null) }}>Corregir datos</button>}
      <button type="submit" className="primary-action" disabled={busy}>{busy ? 'Procesando…' : preview ? 'Registrar compra y completar' : 'Revisar compra'}</button>
    </div>
  </form>
}
