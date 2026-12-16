import CalendarField from '../CalendarField'
import { useRef, useState } from 'react'
import type { FormEvent } from 'react'
import type { ContributionInput } from '../../types/contributions'
import { getImportErrorMessage } from '../../services/importService'
import { localToday } from '../../utils/dates'
const field = 'mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2.5 text-sm focus:border-emerald-500 focus:outline-none focus:ring-2 focus:ring-emerald-100'
export default function ContributionForm({ currencies, onSave, onCancel }: { currencies: string[]; onSave: (input: ContributionInput) => Promise<void>; onCancel: () => void }) {
  const [form, setForm] = useState({ name: '', amount: '', currency: 'EUR', startDate: localToday(), endDate: '' })
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)
  const pending = useRef(false)
  async function submit(event: FormEvent) {
    event.preventDefault(); if (pending.current) return
    pending.current = true; setBusy(true); setError(null)
    try { await onSave({ ...form, name: form.name.trim(), amount: form.amount.trim().replace(',', '.'), endDate: form.endDate || null }) }
    catch (failure) { setError(getImportErrorMessage(failure)) }
    finally { pending.current = false; setBusy(false) }
  }
  return <form onSubmit={submit} aria-label="Nuevo plan mensual" className="rounded-2xl border border-emerald-200 bg-white p-5 sm:p-6"><h3 className="font-semibold text-slate-900">Una aportación cada mes</h3><fieldset disabled={busy} className="mt-4 grid gap-4 sm:grid-cols-2 disabled:opacity-60">
    <label className="text-xs font-medium text-slate-600 sm:col-span-2">Nombre del plan<input required maxLength={100} pattern=".*\S.*" value={form.name} onChange={event => setForm({ ...form, name: event.target.value })} placeholder="Ej. Ahorro mensual para estudios" className={field} /></label>
    <label className="text-xs font-medium text-slate-600">Importe mensual<input required inputMode="decimal" pattern="[0-9]+([.,][0-9]{1,2})?" maxLength={19} value={form.amount} onChange={event => setForm({ ...form, amount: event.target.value })} className={field} /></label>
    <label className="text-xs font-medium text-slate-600">Divisa del plan<select value={form.currency} onChange={event => setForm({ ...form, currency: event.target.value })} className={field}>{[...new Set(['EUR', 'USD', ...currencies])].map(code => <option key={code}>{code}</option>)}</select></label>
    <CalendarField label="Primera aportación" labelClassName="text-xs font-medium text-slate-600" required value={form.startDate} onChange={value => setForm({ ...form, startDate: value })} className={field} />
    <CalendarField label="Fecha final (opcional)" labelClassName="text-xs font-medium text-slate-600" min={form.startDate} value={form.endDate} onChange={value => setForm({ ...form, endDate: value })} className={field} />
    <p className="text-xs leading-5 text-slate-500 sm:col-span-2">Se repetirá el día de la primera aportación. En meses más cortos se usará el último día. El plan organiza tus aportaciones: no mueve dinero ni registra compras.</p>
    {error && <p role="alert" className="rounded-lg bg-red-50 p-3 text-sm text-red-800 sm:col-span-2">{error}</p>}
    <div className="flex justify-end gap-2 sm:col-span-2"><button type="button" onClick={onCancel} className="rounded-lg border border-slate-200 px-3 py-2 text-sm">Cancelar</button><button type="submit" className="rounded-lg bg-emerald-600 px-4 py-2 text-sm font-semibold text-white">{busy ? 'Guardando…' : 'Crear plan mensual'}</button></div>
  </fieldset></form>
}
