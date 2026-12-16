import PageHeading from '../components/PageHeading'
import { useEffect, useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import { LoaderCircle } from 'lucide-react'
import { checkAssetMarketStatus, getMarketStatus } from '../services/marketStatusService'
import type { MarketStatus as Status } from '../services/marketStatusService'
import { getImportErrorMessage } from '../services/importService'
const labels = { CURRENT: 'Reciente', STALE: 'Precio antiguo o fecha inválida', ERROR: 'Error de acceso', NOT_FETCHED: 'Sin consultar', NO_REFERENCE: 'Sin referencia' }
const colors = { CURRENT: 'bg-emerald-50 text-emerald-700', STALE: 'bg-amber-50 text-amber-800', ERROR: 'bg-red-50 text-red-800', NOT_FETCHED: 'bg-slate-100 text-slate-600', NO_REFERENCE: 'bg-slate-100 text-slate-600' }
const stamp = (value: string | null) => value ? value.replace('T', ' ').slice(0, 16) : 'Sin consulta registrada'
export default function MarketStatus() {
  const [rows, setRows] = useState<Status[]>([])
  const [loading, setLoading] = useState(true)
  const [checking, setChecking] = useState<number | null>(null)
  const [filter, setFilter] = useState('ALL')
  const [error, setError] = useState<string | null>(null)
  const [revision, setRevision] = useState(0)
  const pending = useRef(false)
  useEffect(() => {
    const request = new AbortController()
    getMarketStatus(request.signal).then(result => { if (!request.signal.aborted) setRows(result) })
      .catch(failure => { if (!request.signal.aborted) setError(getImportErrorMessage(failure)) })
      .finally(() => { if (!request.signal.aborted) setLoading(false) })
    return () => request.abort()
  }, [revision])
  async function check(id: number) {
    if (pending.current) return
    pending.current = true; setChecking(id); setError(null)
    try { await checkAssetMarketStatus(id) }
    catch (failure) { setError(getImportErrorMessage(failure)) }
    finally {
      try { setRows(await getMarketStatus()) } catch (failure) { setError(getImportErrorMessage(failure)) }
      pending.current = false; setChecking(null)
    }
  }
  function refresh() { setError(null); setLoading(true); setRevision(current => current + 1) }
  return <main className="page-shell">
    <PageHeading eyebrow="CALIDAD DE LOS DATOS" title="Estado de las cotizaciones" description="Conoce la cobertura y la fecha de cada referencia de tu cartera."><button disabled={loading || checking !== null} onClick={refresh} className="secondary-action">Actualizar estado</button></PageHeading>
    <p className="text-xs leading-5 text-slate-500">Abrir esta página solo lee la caché. «Consultar» comprueba el histórico de una referencia respetando la caché diaria y los límites de Twelve Data. Se considera reciente un precio de los últimos siete días. Los gráficos y las valoraciones usan referencias aproximadas, incluso si la cotización es reciente.</p>
    {error && <p role="alert" className="rounded-xl bg-red-50 p-4 text-sm text-red-800">{error}<button onClick={refresh} className="ml-2 underline">Releer estado</button></p>}
    {loading ? <p className="flex items-center gap-2 text-sm text-slate-500"><LoaderCircle size={16} className="animate-spin" />Leyendo cotizaciones guardadas…</p> : <>
      <div className="grid gap-3 sm:grid-cols-3">{[['Referencias recientes', rows.filter(row => row.status === 'CURRENT' && !row.lastError).length], ['Requieren revisión', rows.filter(row => row.status !== 'CURRENT' && row.status !== 'NO_REFERENCE' || row.lastError).length], ['Sin referencia', rows.filter(row => row.status === 'NO_REFERENCE').length]].map(([label, count]) => <div key={label} className="rounded-xl border border-slate-200 bg-white p-4"><p className="text-xs text-slate-500">{label}</p><p className="mt-1 text-2xl font-semibold text-slate-900">{count}</p></div>)}</div>
      <label className="block text-xs font-medium text-slate-600">Filtrar por estado<select value={filter} onChange={event => setFilter(event.target.value)} className="mt-1 block rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm"><option value="ALL">Todos los estados</option>{Object.entries(labels).map(([key, label]) => <option value={key} key={key}>{label}</option>)}</select></label>
      <section className="divide-y divide-slate-100 overflow-hidden surface" aria-label="Estado de referencias">
        {rows.filter(row => filter === 'ALL' || row.status === filter).map(row => <article key={row.assetId} className="space-y-3 p-5 sm:p-6"><div className="flex flex-wrap items-start justify-between gap-3"><div><Link to={`/portfolio/${row.assetId}`} className="font-semibold text-slate-900 hover:text-emerald-700">{row.name}</Link><p className="mt-1 text-xs text-slate-500">{row.platform} · {row.marketSymbol ?? 'Referencia sin configurar'}</p></div><span className={`rounded-full px-3 py-1 text-xs font-medium ${colors[row.status]}`}>{labels[row.status]}</span></div>
          {row.priceDate && <p className="text-sm text-slate-600">Último precio: <strong>{row.priceDate.split('-').reverse().join('/')}</strong> · {row.sourceCurrency}. Guardado: {stamp(row.fetchedAt)}.</p>}
          <p className="text-xs text-slate-500">Último intento: {stamp(row.lastAttempt)}</p>
          {row.lastError && <p className="rounded-lg bg-amber-50 p-3 text-sm text-amber-900">{row.priceDate ? 'Falló la última actualización; se conserva el histórico guardado. ' : ''}{row.lastError}</p>}
          {row.warnings.map(warning => <p key={warning} className="text-xs leading-5 text-slate-500">{warning}</p>)}
          <div className="flex flex-wrap gap-2"><Link to={`/portfolio/${row.assetId}`} state={{ configureReference: !row.marketSymbol }} className="rounded-lg border border-slate-200 px-3 py-2 text-xs font-medium text-slate-600">{row.marketSymbol ? 'Ver curva' : 'Configurar cotización'}</Link>{row.marketSymbol && <button disabled={checking !== null} onClick={() => void check(row.assetId)} className="rounded-lg bg-slate-900 px-3 py-2 text-xs font-semibold text-white disabled:opacity-40">{checking === row.assetId ? 'Consultando…' : 'Consultar'}</button>}</div>
        </article>)}
        {!rows.some(row => filter === 'ALL' || row.status === filter) && <p className="p-8 text-center text-sm text-slate-500">No hay activos con este estado.</p>}
      </section>
    </>}
  </main>
}
