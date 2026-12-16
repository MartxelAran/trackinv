import ContributionPurchaseForm from './ContributionPurchaseForm'
import { Trash2 } from 'lucide-react'
import { useId, useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import type { Contribution } from '../../types/contributions'
import type { Asset, InvestmentTransaction } from '../../types/portfolio'
import { completeContribution, deleteContributionPlan, setContributionActive, undoContribution } from '../../services/contributionService'
import { getImportErrorMessage } from '../../services/importService'
import { money } from '../../utils/planningFormat'
const labels = { COMPLETED: 'Completada', PENDING: 'Pendiente', OVERDUE: 'Vencida', PAUSED: 'En pausa', OUTSIDE_PERIOD: 'Fuera del periodo' }
export default function ContributionCard({ plan, month, assets, purchases, onChanged }: { plan: Contribution; month: string; assets: Asset[]; purchases: InvestmentTransaction[]; onChanged: (message?: string) => void }) {
  const dialog = useRef<HTMLDialogElement>(null)
  const titleId = useId()
  const descriptionId = useId()
  const [buying, setBuying] = useState(false)
  const [linking, setLinking] = useState(false)
  const [selected, setSelected] = useState('')
  const [confirmed, setConfirmed] = useState(false)
  const [busy, setBusy] = useState(false)
  const pending = useRef(false)
  const [error, setError] = useState<string | null>(null)
  async function act(action: () => Promise<void>, message?: string) {
    if (pending.current) return
    pending.current = true; setBusy(true); setError(null)
    try { await action(); dialog.current?.close(); onChanged(message) } catch (failure) { setError(getImportErrorMessage(failure)) }
    finally { pending.current = false; setBusy(false) }
  }
  return <article aria-label={`Plan ${plan.name}`} className="surface p-5 sm:p-6"><div className="flex flex-wrap items-start justify-between gap-3"><div><h3 className="font-semibold text-slate-900">{plan.name}</h3>{plan.assetId && assets[0] && <p className="text-sm text-slate-600">{assets[0].name} · {assets[0].platform}</p>}<p className="mt-1 text-sm text-slate-500">{money(plan.amount, plan.currency)} / mes{plan.dueDate ? ` · fecha ${plan.dueDate.split('-').reverse().join('/')}` : ''}</p></div><span className={`rounded-full px-3 py-1 text-xs font-medium ${plan.status === 'COMPLETED' ? 'bg-emerald-50 text-emerald-700' : plan.status === 'OVERDUE' ? 'bg-amber-50 text-amber-800' : 'bg-slate-100 text-slate-600'}`}>{labels[plan.status]}</span></div>
    {plan.status === 'COMPLETED' && <p className="mt-4 text-sm text-slate-600">Compra #{plan.transactionId} · {money(plan.actualAmount, plan.currency)}{plan.difference !== 0 ? ` · diferencia aceptada: ${money(plan.difference, plan.currency)}` : ''}. <Link to="/transactions" className="font-medium text-emerald-700 underline">Ver historial</Link></p>}
    <fieldset disabled={busy} className="mt-4 space-y-3 disabled:opacity-60">
      <div className="flex flex-wrap gap-2">
        {plan.ready && <button className="primary-action" onClick={() => { setBuying(!buying); setLinking(false); setError(null) }}>{buying ? 'Cancelar' : 'Confirmar compra'}</button>}
        {!buying && (plan.status === 'PENDING' || plan.status === 'OVERDUE') && <button onClick={() => setLinking(!linking)} className="rounded-lg border border-slate-200 px-3 py-2 text-sm">{linking ? 'Cerrar selección' : 'Usar compra existente'}</button>}
        {plan.status === 'COMPLETED' && <button onClick={() => void act(() => undoContribution(plan.id, month))} className="rounded-lg border border-slate-200 px-3 py-2 text-sm">Desvincular compra</button>}
        {!buying && <button onClick={() => void act(() => setContributionActive(plan.id, !plan.active))} className="rounded-lg border border-slate-200 px-3 py-2 text-sm">{plan.active ? 'Pausar plan' : 'Reanudar plan'}</button>}
        {!buying && !linking && <button type="button" className="inline-flex items-center gap-2 rounded-lg px-3 py-2 text-sm font-medium text-red-700 hover:bg-red-50 sm:ml-auto"
          onClick={() => { setError(null); dialog.current?.showModal() }}>
          <Trash2 size={16} aria-hidden="true" />Eliminar plan
        </button>}
      </div>
      {buying && <ContributionPurchaseForm plan={plan} month={month} assets={assets} onSaved={() => onChanged('Compra registrada y aportación completada.')} />}
      {linking && <div className="space-y-3 rounded-xl bg-slate-50 p-4"><p className="text-xs leading-5 text-slate-500">Elige una compra del mes y divisa del plan, con importe y fecha verificados. Una compra solo puede completar una aportación. Desvincularla no borra la operación.</p>{purchases.length ? <><label className="block text-xs font-medium text-slate-600">Compra para esta aportación<select value={selected} onChange={event => { setSelected(event.target.value); setConfirmed(false) }} className="mt-1 w-full rounded-lg border border-slate-300 bg-white p-2 text-sm"><option value="">Selecciona una compra</option>{purchases.map(row => <option key={row.id} value={row.id}>#{row.id} · {row.date} · {row.assetName} · {money(row.totalAmount, plan.currency)}</option>)}</select></label><label className="flex items-start gap-2 text-xs text-slate-600"><input type="checkbox" checked={confirmed} onChange={event => setConfirmed(event.target.checked)} />He revisado la compra y acepto su importe aunque sea distinto del previsto.</label><button disabled={!selected} onClick={() => void act(() => completeContribution(plan.id, month, Number(selected), confirmed))} className="rounded-lg bg-emerald-600 px-3 py-2 text-sm font-semibold text-white disabled:opacity-40">Completar aportación</button></> : <p className="text-sm text-slate-600">No hay compras verificadas disponibles para este mes. <Link to="/import" className="text-emerald-700 underline">Registrar una compra</Link> o revisa las marcas de importe y fecha en Transacciones.</p>}</div>}
    </fieldset>{error && <p role="alert" className="mt-3 rounded-lg bg-red-50 p-3 text-sm text-red-800">{error}</p>}
    <dialog ref={dialog} aria-labelledby={titleId} aria-describedby={descriptionId}
      onCancel={event => { if (pending.current) event.preventDefault() }} onClose={() => setError(null)}
      className="fixed inset-0 m-auto max-h-[85dvh] w-[calc(100%_-_1.5rem)] max-w-md overflow-y-auto rounded-2xl border border-slate-200 bg-white p-5 text-slate-900 backdrop:bg-slate-950/45 sm:p-6">
      <h2 id={titleId} className="text-lg font-semibold [overflow-wrap:anywhere]">¿Eliminar el plan «{plan.name}»?</h2>
      <p id={descriptionId} className="mt-2 text-sm leading-6 text-slate-600">
        Se eliminarán el plan, sus avisos y los vínculos con las compras de todos los meses.
        Los activos y las operaciones se conservarán en tu cartera. Esta acción es definitiva.
      </p>
      {error && <p role="alert" className="mt-3 rounded-lg bg-red-50 p-3 text-sm text-red-800">{error}</p>}
      <div className="mt-5 flex flex-wrap justify-end gap-2">
        <button type="button" disabled={busy} className="secondary-action" onClick={() => dialog.current?.close()}>Cancelar</button>
        <button type="button" disabled={busy} className="min-h-11 rounded-xl bg-red-700 px-4 py-2 text-sm font-semibold text-white hover:bg-red-800 disabled:opacity-50"
          onClick={() => void act(() => deleteContributionPlan(plan.id), 'Plan eliminado. Tus operaciones se han conservado.')}>
          {busy ? 'Eliminando…' : 'Eliminar plan'}
        </button>
      </div>
    </dialog>
  </article>
}
