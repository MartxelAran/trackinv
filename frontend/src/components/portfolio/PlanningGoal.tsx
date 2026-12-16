import CalendarField from '../CalendarField'
import { useState } from 'react'
import type { FormEvent } from 'react'
import { Target } from 'lucide-react'
import type { GoalInput, PortfolioGoal } from '../../types/planning'
import { getImportErrorMessage } from '../../services/importService'
import { money, number } from '../../utils/planningFormat'
const field = 'mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2.5 text-sm focus:border-emerald-500 focus:outline-none focus:ring-2 focus:ring-emerald-100'

export default function PlanningGoal({ goal, currencies, onSave }: {
  goal: PortfolioGoal; currencies: string[]; onSave: (input: GoalInput) => Promise<void>
}) {
  const [editing, setEditing] = useState(goal.amount === null)
  const [amount, setAmount] = useState(goal.amount?.toString() ?? '')
  const [date, setDate] = useState(goal.date ?? '')
  const [currency, setCurrency] = useState(goal.currency)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)

  async function save(remove: boolean) {
    setBusy(true); setError(null)
    try { await onSave({ amount: remove ? null : amount.trim().replace(',', '.'), date: remove ? null : date, currency }); setEditing(false) }
    catch (failure) { setError(getImportErrorMessage(failure)) }
    finally { setBusy(false) }
  }
  function submit(event: FormEvent) { event.preventDefault(); void save(false) }

  return <section className="surface p-5 sm:p-6" aria-label="Objetivo de la cartera">
    <div className="flex flex-wrap items-center justify-between gap-3">
      <div className="flex items-center gap-3"><span className="rounded-xl bg-emerald-50 p-2.5 text-emerald-700"><Target size={23} /></span><div><h3 className="font-semibold text-slate-900">Tu próximo objetivo</h3><p className="mt-1 text-xs text-slate-500">Capital registrado, sin suponer rentabilidades futuras.</p></div></div>
      {!editing && <button onClick={() => setEditing(true)} className="rounded-lg border border-slate-200 px-3 py-2 text-sm text-slate-700">Editar objetivo</button>}
    </div>
    {goal.amount !== null && <div className="mt-6">
      <div className="flex flex-wrap items-end justify-between gap-2"><div><p className="text-xs text-slate-500">Capital neto registrado · {goal.currency}</p><p className="mt-1 text-3xl font-semibold tracking-tight text-slate-900">{money(goal.netInvested, goal.currency)}</p></div><p className="text-sm text-slate-500">de {money(goal.amount, goal.currency)} · {goal.date?.split('-').reverse().join('/')}</p></div>
      <div role="progressbar" aria-label="Progreso del objetivo" aria-valuenow={Math.min(100, Math.max(0, goal.progressPercent ?? 0))} aria-valuemin={0} aria-valuemax={100} className="mt-4 h-3 overflow-hidden rounded-full bg-slate-100"><div className="h-full rounded-full bg-emerald-500 transition-all" style={{ width: `${Math.min(100, Math.max(0, goal.progressPercent ?? 0))}%` }} /></div>
      <p className="mt-2 text-sm font-medium text-emerald-700">{number(goal.progressPercent)} % del objetivo{goal.remaining === 0 ? ' · Objetivo alcanzado' : ''}</p>
      <dl className="mt-5 grid gap-4 sm:grid-cols-3">
        <div className="rounded-xl bg-slate-50 p-4"><dt className="text-xs text-slate-500">Falta por registrar</dt><dd className="mt-1 text-lg font-semibold">{money(goal.remaining, goal.currency)}</dd></div>
        <div className="rounded-xl bg-slate-50 p-4"><dt className="text-xs text-slate-500">Aportación mensual orientativa</dt><dd className="mt-1 text-lg font-semibold">{money(goal.monthlyContribution, goal.currency)}</dd><p className="mt-1 text-xs text-slate-500">{goal.remaining === 0 ? 'Objetivo alcanzado con el capital registrado' : goal.contributionMonths ? `${goal.contributionMonths} meses, incluido el mes actual` : 'Actualiza la fecha para planificar aportaciones'}</p></div>
        <div className="rounded-xl bg-slate-50 p-4"><dt className="text-xs text-slate-500">Valor de mercado estimado</dt><dd className="mt-1 text-lg font-semibold">{money(goal.estimatedMarketValue, goal.currency)}</dd><p className="mt-1 text-xs text-slate-500">Se muestra aparte del progreso por capital.</p></div>
      </dl>
      {goal.overdue && <p role="status" className="mt-4 rounded-lg bg-amber-50 p-3 text-sm text-amber-900">La fecha ha pasado y aún queda capital para alcanzar el objetivo. Puedes cambiar el importe o la fecha.</p>}
    </div>}
    <p className="mt-4 text-xs leading-5 text-slate-500">El capital neto es compras menos ventas en {goal.currency}; no representa depósitos bancarios ni incluye dividendos como aportaciones. Las otras divisas se mantienen separadas. El valor de mercado se estima con tus referencias y puede diferir del valor real del producto.</p>
    {goal.estimatedTransactions && <p className="mt-2 text-xs text-amber-800">El capital incluye operaciones con importes estimados.</p>}
    {editing && <form onSubmit={submit} className="mt-5 border-t border-slate-100 pt-5"><fieldset disabled={busy} className="space-y-4 disabled:opacity-60">
      <div className="grid gap-4 sm:grid-cols-3">
        <label className="text-xs font-medium text-slate-600">Importe objetivo<input required inputMode="decimal" pattern="[0-9]+([.,][0-9]{1,2})?" maxLength={19} value={amount} onChange={event => setAmount(event.target.value)} placeholder="Ej. 30000" className={field} /></label>
        <CalendarField label="Fecha objetivo" labelClassName="text-xs font-medium text-slate-600" required value={date} onChange={value => setDate(value)} className={field} />
        <label className="text-xs font-medium text-slate-600">Divisa del objetivo<select value={currency} onChange={event => setCurrency(event.target.value)} className={field}>{[...new Set(['EUR', 'USD', goal.currency, ...currencies])].map(code => <option key={code}>{code}</option>)}</select></label>
      </div>
      {error && <p role="alert" className="rounded-lg bg-red-50 p-3 text-sm text-red-800">{error}</p>}
      <div className="flex flex-wrap justify-end gap-2">
        {goal.amount !== null && <><button type="button" onClick={() => void save(true)} className="mr-auto px-3 py-2 text-sm text-red-700">Retirar objetivo</button><button type="button" onClick={() => { setEditing(false); setAmount(String(goal.amount)); setDate(goal.date ?? ''); setCurrency(goal.currency); setError(null) }} className="rounded-lg border border-slate-200 px-3 py-2 text-sm">Cancelar</button></>}
        <button type="submit" className="rounded-lg bg-emerald-600 px-4 py-2 text-sm font-semibold text-white hover:bg-emerald-700">{busy ? 'Guardando…' : 'Guardar objetivo'}</button>
      </div>
    </fieldset></form>}
  </section>
}
