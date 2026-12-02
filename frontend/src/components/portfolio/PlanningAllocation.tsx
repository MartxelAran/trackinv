import { useState } from 'react'
import type { FormEvent } from 'react'
import { Link } from 'react-router-dom'
import type { Allocation, AllocationInput } from '../../types/planning'
import { getImportErrorMessage } from '../../services/importService'
import { money, number } from '../../utils/planningFormat'

export default function PlanningAllocation({ allocation, onSave }: { allocation: Allocation; onSave: (input: AllocationInput) => Promise<void> }) {
  const [editing, setEditing] = useState(!allocation.configured)
  const [weights, setWeights] = useState<Record<number, string>>(() => Object.fromEntries(allocation.rows.map(row => [row.assetId, String(row.targetPercent ?? 0)])))
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)
  async function save(clear: boolean) {
    setBusy(true); setError(null)
    try {
      await onSave({ currency: allocation.currency, weights: clear ? [] : allocation.rows.map(row => ({ assetId: row.assetId, percent: weights[row.assetId].trim().replace(',', '.') || '0' })) })
      setEditing(false)
    } catch (failure) { setError(getImportErrorMessage(failure)) }
    finally { setBusy(false) }
  }
  function submit(event: FormEvent) { event.preventDefault(); void save(false) }
  return <section aria-label={`Distribución objetivo ${allocation.currency}`} className="overflow-hidden surface">
    <div className="flex flex-wrap items-center justify-between gap-3 border-b border-slate-100 p-5 sm:px-6"><div><h3 className="font-semibold text-slate-900">Distribución objetivo · {allocation.currency}</h3><p className="mt-1 text-sm text-slate-500">Valor estimado disponible: {money(allocation.totalValue, allocation.currency)}</p></div>{!editing && <button onClick={() => setEditing(true)} className="rounded-lg border border-slate-200 px-3 py-2 text-sm">Editar distribución</button>}</div>
    <div className="space-y-3 px-5 pt-4 sm:px-6">
      <p className="text-xs leading-5 text-slate-500">Define el peso de cada activo; deben sumar exactamente 100 % en esta divisa. Un 0 % propone salir de esa posición. No se combinan divisas ni se presupone efectivo fuera de los activos registrados.</p>
      {allocation.warnings.map(warning => <p role="status" key={warning} className="rounded-lg border border-amber-200 bg-amber-50 p-3 text-xs leading-5 text-amber-900">{warning}</p>)}
      {editing ? <p className="text-xs font-medium text-slate-600">Guarda la distribución para calcular los ajustes con los nuevos porcentajes.</p> : allocation.ready && <p className="rounded-lg bg-emerald-50 p-3 text-xs leading-5 text-emerald-900">Simulación disponible con valoraciones estimadas. Los ajustes redistribuyen el valor actual; no incluyen impuestos, comisiones ni nuevas aportaciones, y no generan operaciones.</p>}
    </div>
    <form onSubmit={submit}><fieldset disabled={busy} className="disabled:opacity-60">
      <div className="mt-4 overflow-x-auto"><table className="w-full min-w-[760px] text-left text-sm"><thead className="bg-slate-50 text-xs text-slate-500"><tr><th className="px-5 py-3">Activo</th><th className="px-3 py-3 text-right">Valor estimado</th><th className="px-3 py-3 text-right">Actual</th><th className="px-3 py-3 text-right">Objetivo</th><th className="px-3 py-3 text-right">Desviación</th><th className="px-5 py-3 text-right">Ajuste teórico</th></tr></thead><tbody className="divide-y divide-slate-100">
        {allocation.rows.map(row => <tr key={row.assetId}>
          <td className="px-5 py-4"><Link className="font-medium text-slate-800 hover:text-emerald-700" to={`/portfolio?assetId=${row.assetId}`}>{row.name}</Link><span className="mt-1 block text-xs text-slate-500">{row.platform}{row.priceDate ? ` · precio ${row.priceDate.split('-').reverse().join('/')}` : ''}</span></td>
          <td className="px-3 py-4 text-right tabular-nums">{money(row.currentValue, allocation.currency)}</td>
          <td className="px-3 py-4 text-right tabular-nums">{row.currentPercent === null ? '—' : `${number(row.currentPercent)} %`}</td>
          <td className="px-3 py-4 text-right">{editing ? <label className="inline-flex items-center gap-1"><span className="sr-only">Peso objetivo de {row.name} en {row.platform}</span><input aria-label={`Peso objetivo de ${row.name} en ${row.platform}`} inputMode="decimal" required pattern="[0-9]+([.,][0-9]{1,2})?" maxLength={6} value={weights[row.assetId]} onChange={event => setWeights(current => ({ ...current, [row.assetId]: event.target.value }))} className="w-20 rounded-lg border border-slate-300 px-2 py-2 text-right focus:border-emerald-500 focus:outline-none" /> %</label> : `${number(row.targetPercent ?? 0)} %`}</td>
          <td className="px-3 py-4 text-right tabular-nums">{editing || row.deviationPoints === null ? '—' : `${row.deviationPoints > 0 ? '+' : ''}${number(row.deviationPoints)} pp`}</td>
          <td className="px-5 py-4 text-right"><span className={`font-medium ${editing || row.adjustment === null || row.adjustment === 0 ? 'text-slate-500' : row.adjustment > 0 ? 'text-emerald-700' : 'text-amber-800'}`}>{editing ? 'Guarda para recalcular' : row.adjustment === null ? 'No disponible' : row.adjustment === 0 ? 'Sin ajuste' : `${row.adjustment > 0 ? 'Añadir' : 'Reducir'} ${money(Math.abs(row.adjustment), allocation.currency)}`}</span>{!editing && row.targetValue !== null && <span className="mt-1 block text-xs text-slate-500">Valor objetivo: {money(row.targetValue, allocation.currency)}</span>}</td>
        </tr>)}
      </tbody></table></div>
      {error && <p role="alert" className="mx-5 mt-4 rounded-lg bg-red-50 p-3 text-sm text-red-800">{error}</p>}
      {editing && <div className="flex flex-wrap justify-end gap-2 border-t border-slate-100 p-5">{allocation.configured && <><button type="button" onClick={() => void save(true)} className="mr-auto px-3 py-2 text-sm text-red-700">Retirar distribución</button><button type="button" onClick={() => { setEditing(false); setWeights(Object.fromEntries(allocation.rows.map(row => [row.assetId, String(row.targetPercent ?? 0)]))); setError(null) }} className="rounded-lg border border-slate-200 px-3 py-2 text-sm">Cancelar</button></>}<button type="submit" className="rounded-lg bg-slate-900 px-4 py-2 text-sm font-semibold text-white">{busy ? 'Guardando…' : 'Guardar distribución'}</button></div>}
    </fieldset></form>
  </section>
}
