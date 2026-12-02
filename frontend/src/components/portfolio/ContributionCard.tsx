import { useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import type { Contribution } from '../../types/contributions'
import type { InvestmentTransaction } from '../../types/portfolio'
import { completeContribution, setContributionActive, undoContribution } from '../../services/contributionService'
import { getImportErrorMessage } from '../../services/importService'
import { money } from '../../utils/planningFormat'
const labels = { COMPLETED: 'Completada', PENDING: 'Pendiente', OVERDUE: 'Vencida', PAUSED: 'En pausa', OUTSIDE_PERIOD: 'Fuera del periodo' }
export default function ContributionCard({ plan, month, purchases, onChanged }: { plan: Contribution; month: string; purchases: InvestmentTransaction[]; onChanged: () => void }) {
  const [linking, setLinking] = useState(false)
  const [selected, setSelected] = useState('')
  const [confirmed, setConfirmed] = useState(false)
  const [busy, setBusy] = useState(false)
  const pending = useRef(false)
  const [error, setError] = useState<string | null>(null)
  async function act(action: () => Promise<void>) {
    if (pending.current) return
    pending.current = true; setBusy(true); setError(null)
    try { await action(); onChanged() } catch (failure) { setError(getImportErrorMessage(failure)) }
    finally { pending.current = false; setBusy(false) }
  }
  return <article aria-label={`Plan ${plan.name}`} className="surface p-5 sm:p-6"><div className="flex flex-wrap items-start justify-between gap-3"><div><h3 className="font-semibold text-slate-900">{plan.name}</h3><p className="mt-1 text-sm text-slate-500">{money(plan.amount, plan.currency)} / mes{plan.dueDate ? ` · fecha ${plan.dueDate.split('-').reverse().join('/')}` : ''}</p></div><span className={`rounded-full px-3 py-1 text-xs font-medium ${plan.status === 'COMPLETED' ? 'bg-emerald-50 text-emerald-700' : plan.status === 'OVERDUE' ? 'bg-amber-50 text-amber-800' : 'bg-slate-100 text-slate-600'}`}>{labels[plan.status]}</span></div>
    {plan.status === 'COMPLETED' && <p className="mt-4 text-sm text-slate-600">Compra #{plan.transactionId} · {money(plan.actualAmount, plan.currency)}{plan.difference !== 0 ? ` · diferencia aceptada: ${money(plan.difference, plan.currency)}` : ''}. <Link to="/transactions" className="font-medium text-emerald-700 underline">Ver historial</Link></p>}
    <fieldset disabled={busy} className="mt-4 space-y-3 disabled:opacity-60">
      <div className="flex flex-wrap gap-2">{(plan.status === 'PENDING' || plan.status === 'OVERDUE') && <button onClick={() => setLinking(!linking)} className="rounded-lg bg-slate-900 px-3 py-2 text-sm font-medium text-white">{linking ? 'Cerrar selección' : 'Vincular compra realizada'}</button>}
        {plan.status === 'COMPLETED' && <button onClick={() => void act(() => undoContribution(plan.id, month))} className="rounded-lg border border-slate-200 px-3 py-2 text-sm">Desvincular compra</button>}
        <button onClick={() => void act(() => setContributionActive(plan.id, !plan.active))} className="rounded-lg border border-slate-200 px-3 py-2 text-sm">{plan.active ? 'Pausar plan' : 'Reanudar plan'}</button></div>
      {linking && <div className="space-y-3 rounded-xl bg-slate-50 p-4"><p className="text-xs leading-5 text-slate-500">Elige una compra del mes y divisa del plan, con importe y fecha verificados. Una compra solo puede completar una aportación. Desvincularla no borra la operación.</p>{purchases.length ? <><label className="block text-xs font-medium text-slate-600">Compra para esta aportación<select value={selected} onChange={event => { setSelected(event.target.value); setConfirmed(false) }} className="mt-1 w-full rounded-lg border border-slate-300 bg-white p-2 text-sm"><option value="">Selecciona una compra</option>{purchases.map(row => <option key={row.id} value={row.id}>#{row.id} · {row.date} · {row.assetName} · {money(row.totalAmount, plan.currency)}</option>)}</select></label><label className="flex items-start gap-2 text-xs text-slate-600"><input type="checkbox" checked={confirmed} onChange={event => setConfirmed(event.target.checked)} />He revisado la compra y acepto su importe aunque sea distinto del previsto.</label><button disabled={!selected} onClick={() => void act(() => completeContribution(plan.id, month, Number(selected), confirmed))} className="rounded-lg bg-emerald-600 px-3 py-2 text-sm font-semibold text-white disabled:opacity-40">Completar aportación</button></> : <p className="text-sm text-slate-600">No hay compras verificadas disponibles para este mes. <Link to="/import" className="text-emerald-700 underline">Registrar una compra</Link> o revisa las marcas de importe y fecha en Transacciones.</p>}</div>}
    </fieldset>{error && <p role="alert" className="mt-3 rounded-lg bg-red-50 p-3 text-sm text-red-800">{error}</p>}
  </article>
}
