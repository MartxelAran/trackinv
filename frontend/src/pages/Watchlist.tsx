import { lazy, Suspense, useEffect, useRef, useState } from 'react'
import { Plus, Star, Trash2, X } from 'lucide-react'
import PageHeading from '../components/PageHeading'
import SymbolSearch from '../components/SymbolSearch'
import { addWatchlist, deleteWatchlist, getWatchlist, getWatchlistHistory } from '../services/portfolioFeaturesService'
import { getImportErrorMessage } from '../services/importService'
import type { WatchlistInput, WatchlistItem } from '../types/portfolioFeatures'
import type { MarketHistory } from '../types/portfolio'
const MarketPriceChart = lazy(() => import('../components/dashboard/MarketPriceChart'))
const empty: WatchlistInput = { name: '', symbol: '', currency: 'EUR', notes: '' }
export default function Watchlist() {
  const [items, setItems] = useState<WatchlistItem[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)
  const [editing, setEditing] = useState(false)
  const [input, setInput] = useState<WatchlistInput>(empty)
  const [busy, setBusy] = useState(false)
  const [selected, setSelected] = useState<WatchlistItem | null>(null)
  const [history, setHistory] = useState<MarketHistory | null>(null)
  const [chartLoading, setChartLoading] = useState(false)
  const [chartError, setChartError] = useState<string | null>(null)
  const [remove, setRemove] = useState<number | null>(null)
  const pending = useRef(false)
  const historyRequest = useRef<AbortController | null>(null)
  const chartPanel = useRef<HTMLElement>(null)
  useEffect(() => {
    const request = new AbortController()
    getWatchlist(request.signal).then(result => { if (!request.signal.aborted) setItems(result) })
      .catch(failure => { if (!request.signal.aborted) setError(getImportErrorMessage(failure)) })
      .finally(() => { if (!request.signal.aborted) setLoading(false) })
    return () => { request.abort(); historyRequest.current?.abort() }
  }, [])
  async function save() {
    if (pending.current) return
    pending.current = true; setBusy(true); setError(null)
    try { const saved = await addWatchlist({ ...input, symbol: input.symbol.trim().toUpperCase() }); setItems(current => [saved, ...current]); setInput(empty); setEditing(false) }
    catch (failure) { setError(getImportErrorMessage(failure)) }
    finally { pending.current = false; setBusy(false) }
  }
  function closeChart() { historyRequest.current?.abort(); setSelected(null); setHistory(null); setChartError(null); setChartLoading(false) }
  async function deleteItem(id: number) {
    if (pending.current) return
    pending.current = true; setBusy(true); setError(null)
    try { await deleteWatchlist(id); setItems(current => current.filter(row => row.id !== id)); setRemove(null); if (selected?.id === id) closeChart() }
    catch (failure) { setError(getImportErrorMessage(failure)) }
    finally { pending.current = false; setBusy(false) }
  }
  async function openChart(item: WatchlistItem) {
    historyRequest.current?.abort()
    const request = new AbortController(); historyRequest.current = request
    setSelected(item); setHistory(null); setChartError(null); setChartLoading(true)
    requestAnimationFrame(() => chartPanel.current?.scrollIntoView({ block: 'start', behavior: 'smooth' }))
    try {
      const result = await getWatchlistHistory(item.id, request.signal)
      if (!request.signal.aborted) {
        setHistory(result)
        setItems(current => current.map(row => row.id === item.id ? { ...row, latestClose: result.latestClose, priceDate: result.latestDate, priceCurrency: result.currency, warning: result.warnings.length ? result.warnings.join(' ') : null } : row))
      }
    } catch (failure) { if (!request.signal.aborted) setChartError(getImportErrorMessage(failure)) }
    finally { if (!request.signal.aborted) setChartLoading(false) }
  }
  return <main className="page-shell">
    <PageHeading eyebrow="Productos por explorar" title="Lista de seguimiento" description="Guarda productos que te interesan y consulta su evolución sin registrarlos como inversiones ni alterar tus posiciones."><button className="primary-action" onClick={() => setEditing(current => !current)}><Plus size={16} />Añadir producto</button></PageHeading>
    {error && <p role="alert" className="rounded-xl bg-red-50 p-4 text-sm text-red-800">{error}</p>}
    {editing && <section className="surface space-y-4 p-4 sm:p-5" aria-label="Añadir a seguimiento"><div className="flex items-center justify-between"><h2 className="font-semibold text-slate-900">Nuevo producto</h2><button disabled={busy} onClick={() => setEditing(false)} aria-label="Cerrar formulario de seguimiento" className="rounded-lg p-2 text-slate-500"><X size={18} /></button></div><SymbolSearch disabled={busy} onSelect={symbol => setInput(current => ({ ...current, name: symbol.name, symbol: symbol.marketSymbol, currency: /^[A-Z]{3}$/.test(symbol.currency) ? symbol.currency : 'EUR' }))} />
      <form className="grid gap-4 sm:grid-cols-2" onSubmit={event => { event.preventDefault(); void save() }}><label className="text-xs font-medium text-slate-600">Nombre<input required maxLength={255} disabled={busy} value={input.name} onChange={event => setInput({ ...input, name: event.target.value })} className="mt-1 block w-full rounded-lg border border-slate-200 bg-white p-3 text-sm" /></label><label className="text-xs font-medium text-slate-600">Símbolo de seguimiento<input required maxLength={100} disabled={busy} value={input.symbol} onChange={event => setInput({ ...input, symbol: event.target.value })} placeholder="Ej.: SPY:NYSE" className="mt-1 block w-full rounded-lg border border-slate-200 bg-white p-3 text-sm" /></label><label className="text-xs font-medium text-slate-600">Divisa del producto<input required pattern="[A-Z]{3}" maxLength={3} disabled={busy} value={input.currency} onChange={event => setInput({ ...input, currency: event.target.value.toUpperCase() })} className="mt-1 block w-full rounded-lg border border-slate-200 bg-white p-3 text-sm" /></label><label className="text-xs font-medium text-slate-600">Notas<textarea maxLength={1000} disabled={busy} value={input.notes} onChange={event => setInput({ ...input, notes: event.target.value })} className="mt-1 block w-full rounded-lg border border-slate-200 bg-white p-3 text-sm" /></label><div className="flex flex-wrap items-center gap-3 sm:col-span-2"><button className="primary-action" disabled={busy}>{busy ? 'Guardando…' : 'Guardar en seguimiento'}</button><p className="text-xs text-slate-500">También puedes escribir el símbolo manualmente. El acceso al histórico se comprueba al abrir la curva.</p></div></form>
    </section>}
    {loading ? <p role="status" className="text-sm text-slate-500">Cargando productos…</p> : items.length === 0 ? <section className="surface p-8 text-center"><Star className="mx-auto mb-3 text-emerald-600" /><h2 className="font-semibold text-slate-800">Tu próxima inversión puede empezar aquí</h2><p className="mt-2 text-sm text-slate-500">Añade un producto desde el buscador o escribe su símbolo.</p></section> : <section aria-label="Productos en seguimiento" className="grid gap-4 xl:grid-cols-2">{items.map(item => <article key={item.id} className="surface min-w-0 space-y-4 p-5"><div className="flex items-start justify-between gap-3"><div className="min-w-0"><h2 className="break-words font-semibold text-slate-900">{item.name}</h2><p className="mt-1 break-words text-xs text-slate-500">{item.symbol} · {item.currency}</p></div><Star size={18} className="shrink-0 text-emerald-600" /></div><div><p className="text-lg font-semibold tabular-nums text-slate-900">{item.latestClose === null ? 'Sin cotización guardada' : new Intl.NumberFormat('es-ES', { style: 'currency', currency: item.priceCurrency }).format(item.latestClose)}</p><p className="mt-1 text-[11px] text-slate-500">{item.priceDate ? `Último cierre: ${item.priceDate}` : 'Consulta la curva para descargar precios.'}</p></div>{item.notes && <p className="whitespace-pre-wrap break-words text-xs leading-5 text-slate-600">{item.notes}</p>}{item.warning && <p className="text-xs text-amber-700">{item.warning}</p>}<div className="flex flex-wrap gap-2"><button onClick={() => void openChart(item)} className="secondary-action">Ver curva</button><button aria-label={`Quitar ${item.name} de seguimiento`} disabled={busy} onClick={() => setRemove(item.id)} className="rounded-lg px-3 text-xs text-slate-500"><Trash2 size={16} /></button></div>{remove === item.id && <div className="flex flex-wrap items-center gap-3 rounded-xl bg-slate-50 p-3 text-xs text-slate-600"><span>¿Quitar este producto de la lista?</span><button disabled={busy} onClick={() => void deleteItem(item.id)} className="font-semibold text-red-700">Quitar producto</button><button disabled={busy} onClick={() => setRemove(null)}>Cancelar</button></div>}</article>)}</section>}
    {selected && <section ref={chartPanel} className="surface space-y-4 p-4 sm:p-5" aria-label={`Curva de seguimiento de ${selected.name}`}><div className="flex items-center justify-between gap-3"><h2 className="break-words font-semibold text-slate-900">{selected.name}</h2><button onClick={closeChart} aria-label="Cerrar curva de seguimiento" className="shrink-0 rounded-lg p-2 text-slate-500"><X size={18} /></button></div>{chartLoading && <p role="status" className="text-sm text-slate-500">Consultando el histórico del proveedor…</p>}{chartError && <p role="alert" className="text-sm text-red-700">{chartError}</p>}{history && <><div className="space-y-2">{history.warnings.map(warning => <p key={warning} className="text-xs text-amber-700">{warning}</p>)}</div>{history.prices.length ? <Suspense fallback={<p className="text-sm text-slate-500">Preparando gráfico…</p>}><MarketPriceChart key={selected.id} {...history} symbol={history.marketSymbol} transactions={[]} transactionCurrency={history.currency} showTrades={false} /></Suspense> : <p className="text-sm text-slate-500">No hay precios disponibles para este producto.</p>}</>}</section>}
  </main>
}
