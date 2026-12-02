import PageHeading from '../components/PageHeading'
import { useEffect, useState } from 'react'
import { LoaderCircle, RefreshCw } from 'lucide-react'
import { Link } from 'react-router-dom'
import { useWorkspace } from '../contexts/WorkspaceContext'
import { getPortfolioPlan, savePortfolioAllocation, savePortfolioGoal } from '../services/planningService'
import { getImportErrorMessage } from '../services/importService'
import type { AllocationInput, GoalInput, PortfolioPlan } from '../types/planning'
import PlanningGoal from '../components/portfolio/PlanningGoal'
import PlanningAllocation from '../components/portfolio/PlanningAllocation'

export default function Planning() {
  const { activePortfolio } = useWorkspace()
  const [data, setData] = useState<PortfolioPlan | null>(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)
  const [notice, setNotice] = useState<string | null>(null)
  useEffect(() => {
    const request = new AbortController()
    getPortfolioPlan(request.signal).then(result => { if (!request.signal.aborted) setData(result) })
      .catch(failure => { if (!request.signal.aborted) setError(getImportErrorMessage(failure)) })
      .finally(() => { if (!request.signal.aborted) setLoading(false) })
    return () => request.abort()
  }, [])
  async function refresh() {
    setLoading(true); setError(null)
    try { setData(await getPortfolioPlan()) }
    catch (failure) { setError(getImportErrorMessage(failure)) }
    finally { setLoading(false) }
  }
  async function goal(input: GoalInput) {
    await savePortfolioGoal(input); setNotice(input.amount === null ? 'Objetivo retirado.' : 'Objetivo guardado en esta cartera.'); await refresh()
  }
  async function allocation(input: AllocationInput) {
    await savePortfolioAllocation(input); setNotice(input.weights.length ? 'Distribución guardada en esta cartera.' : 'Distribución retirada.'); await refresh()
  }
  return <main className="page-shell">
    <PageHeading eyebrow="TU FUTURO" title={`Planifica ${activePortfolio?.name ?? "tu cartera"}`} description="Un objetivo claro. Una distribución con intención."><button disabled={loading} onClick={() => void refresh()} className="secondary-action"><RefreshCw size={15} />Actualizar</button></PageHeading>
    {notice && <p role="status" className="rounded-lg border border-emerald-200 bg-emerald-50 p-3 text-sm text-emerald-800">{notice}</p>}
    {error && <div role="alert" className="rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-800">{error}<button onClick={() => void refresh()} className="ml-3 underline">Reintentar</button></div>}
    {loading ? <p className="flex items-center gap-2 text-sm text-slate-500"><LoaderCircle size={17} className="animate-spin" />Consultando el plan y las valoraciones…</p> : data && <>
      <PlanningGoal goal={data.goal} currencies={data.allocations.map(item => item.currency)} onSave={goal} />
      <div><h2 className="text-lg font-semibold text-slate-900">Distribución y rebalanceo</h2><p className="mt-1 text-sm text-slate-500">Cada divisa tiene su propia distribución. Los ajustes son importes orientativos, no órdenes de compra o venta.</p></div>
      {data.allocations.length ? data.allocations.map(item => <PlanningAllocation key={item.currency} allocation={item} onSave={allocation} />) : <div className="rounded-2xl border border-dashed border-slate-300 bg-white p-8 text-center"><p className="text-sm text-slate-500">Añade activos para definir tu distribución. Puedes guardar tu objetivo desde ahora.</p><Link to="/import" className="mt-3 inline-block text-sm font-semibold text-emerald-700">Añadir inversiones</Link></div>}
    </>}
  </main>
}
