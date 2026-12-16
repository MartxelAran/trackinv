import CalendarField from '../components/CalendarField'
import { useEffect, useId, useMemo, useState } from 'react'
import { Link } from 'react-router-dom'
import { CartesianGrid, ComposedChart, Line, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts'
import PageHeading from '../components/PageHeading'
import MarketChartRange from '../components/dashboard/MarketChartRange'
import { getEvolution } from '../services/portfolioFeaturesService'
import { getImportErrorMessage } from '../services/importService'
import type { EvolutionPoint, EvolutionSeries, PortfolioEvolution } from '../types/portfolioFeatures'
import { localToday } from '../utils/dates'

const money = (value: number | null, currency: string) => value === null ? 'Sin valoración completa' : new Intl.NumberFormat('es-ES', { style: 'currency', currency }).format(value)
export default function Evolution() {
  const [data, setData] = useState<PortfolioEvolution | null>(null)
  const [from, setFrom] = useState('')
  const [to, setTo] = useState('')
  const [request, setRequest] = useState({ from: '', to: '', revision: 0 })
  const [currency, setCurrency] = useState('')
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)
  useEffect(() => {
    const controller = new AbortController()
    getEvolution(request.from, request.to, controller.signal).then(result => { if (!controller.signal.aborted) { setData(result); setError(null); setLoading(false) } })
      .catch(failure => { if (!controller.signal.aborted) { setError(getImportErrorMessage(failure)); setLoading(false) } })
    return () => controller.abort()
  }, [request])
  const series = data?.currencies.find(row => row.currency === currency) ?? data?.currencies[0]
  const last = series?.points.at(-1)
  return <main className="page-shell">
    <PageHeading eyebrow="Mi patrimonio" title="Evolución de tu cartera" description="Tu capital registrado y el valor estimado de las inversiones que conservas, día a día y por divisa."><Link to="/market-status" className="secondary-action">Revisar cotizaciones</Link></PageHeading>
    <form className="surface flex flex-wrap items-end gap-3 p-4" onSubmit={event => { event.preventDefault(); setLoading(true); setError(null); setRequest({ from, to, revision: request.revision + 1 }) }}>
      <CalendarField label="Desde" labelClassName="text-xs text-slate-600" value={from} max={to || localToday()} onChange={value => setFrom(value)} className="mt-1 block rounded-lg border border-slate-200 bg-white p-2 text-sm" />
      <CalendarField label="Hasta" labelClassName="text-xs text-slate-600" value={to} min={from || undefined} max={localToday()} onChange={value => setTo(value)} className="mt-1 block rounded-lg border border-slate-200 bg-white p-2 text-sm" />
      <button disabled={loading} className="primary-action">{loading ? 'Calculando…' : 'Aplicar intervalo'}</button>
      {data && <label className="text-xs text-slate-600">Divisa<select aria-label="Divisa de evolución" value={series?.currency ?? ''} onChange={event => setCurrency(event.target.value)} className="mt-1 block rounded-lg border border-slate-200 bg-white p-2 text-sm">{data.currencies.map(row => <option key={row.currency}>{row.currency}</option>)}</select></label>}
    </form>
    {error && <p role="alert" className="rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-800">{error}</p>}
    {loading ? <p role="status" className="text-sm text-slate-500">Reconstruyendo el histórico desde tus operaciones…</p> : !error && !series ? <section className="surface p-8 text-center"><p className="text-sm text-slate-600">Registra tu primera operación para ver la evolución.</p><Link to="/import" className="secondary-action mt-4">Añadir inversiones</Link></section> : !error && series && <>
      {last && <section className="grid gap-3 sm:grid-cols-3">{[['Capital neto registrado', money(last.netInvested, series.currency)], ['Valor estimado al final del intervalo', money(last.marketValue, series.currency)], ['Resultado estimado con ventas y dividendos', money(last.gainLoss, series.currency)]].map(([label, value]) => <div key={label} className="surface min-w-0 p-4"><p className="text-xs text-slate-500">{label}</p><p className="mt-2 break-words text-lg font-semibold tabular-nums text-slate-900">{value}</p></div>)}</section>}
      <section className="surface space-y-4 p-4 sm:p-5" aria-label="Curva de la cartera">
        <div className="flex flex-wrap justify-between gap-3 text-xs"><span className="text-slate-600">{data?.from} — {data?.to} · {series.currency}</span><div className="flex gap-4"><span className="text-slate-600">― Capital neto</span><span className="text-emerald-700">― Valor estimado</span></div></div>
        <EvolutionCurve key={`${series.currency}:${data?.from}:${data?.to}:${request.revision}`} series={series} />
        {last && <p className="text-xs text-slate-500">Dividendos netos acumulados: {money(last.dividends, series.currency)} · Comisiones independientes: {money(last.fees, series.currency)}.</p>}
        {series.points.some(row => row.marketValue === null) && <p role="status" className="rounded-xl bg-amber-50 p-3 text-xs text-amber-800">Hay tramos sin valoración completa. La curva estimada se interrumpe cuando faltan unidades o precios suficientes; no se suman valoraciones parciales.</p>}
        {series.points.some(row => row.estimatedAmountsIncluded) && <p className="text-xs text-amber-700">Este intervalo incluye importes estimados o fechas de orden. Revisa las operaciones para mejorar la precisión.</p>}
      </section>
    </>}
    {data && <details className="surface p-4"><summary className="cursor-pointer text-sm font-medium text-slate-700">Cómo se calcula y qué limitaciones tiene</summary><ul className="mt-3 list-disc space-y-2 pl-5 text-xs leading-5 text-slate-500">{data.warnings.map(warning => <li key={warning}>{warning}</li>)}</ul></details>}
  </main>
}
function EvolutionCurve({ series }: { series: EvolutionSeries }) {
  const [zoom, setZoom] = useState<{ from: string; to: string } | null>(null)
  const help = useId()
  const points = useMemo(() => zoom ? series.points.filter(row => row.date >= zoom.from && row.date <= zoom.to) : series.points, [series.points, zoom])
  return <>
    <div className="flex flex-wrap items-center justify-between gap-2 text-xs text-slate-500"><p id={help}>Arrastra para ampliar. Doble clic restablece el intervalo consultado.</p>{zoom && <button className="font-medium text-emerald-700" onClick={() => setZoom(null)}>Restablecer zoom</button>}</div>
    <MarketChartRange points={points} descriptionId={help} onSelect={(from, to) => setZoom({ from, to })} onReset={() => setZoom(null)}>
      <ResponsiveContainer width="100%" height="100%"><ComposedChart data={points} margin={{ top: 12, right: 18, left: 6, bottom: 4 }}>
        <CartesianGrid stroke="var(--chart-grid)" strokeDasharray="4 4" vertical={false} />
        <XAxis dataKey="date" tick={{ fill: 'var(--chart-muted)', fontSize: 10 }} tickFormatter={date => String(date).split('-').reverse().join('/')} minTickGap={45} tickLine={false} />
        <YAxis width={82} tick={{ fill: 'var(--chart-muted)', fontSize: 10 }} tickFormatter={value => new Intl.NumberFormat('es-ES', { style: 'currency', currency: series.currency, notation: 'compact' }).format(Number(value))} tickLine={false} axisLine={false} />
        <Tooltip content={<EvolutionTooltip currency={series.currency} />} />
        <Line dataKey="netInvested" name="Capital neto" stroke="var(--chart-line)" strokeDasharray="5 4" dot={false} isAnimationActive={false} />
        <Line dataKey="marketValue" name="Valor estimado" stroke="var(--chart-accent)" strokeWidth={2.5} dot={false} connectNulls={false} isAnimationActive={false} />
      </ComposedChart></ResponsiveContainer>
    </MarketChartRange>
  </>
}
function EvolutionTooltip({ active, payload, currency }: { active?: boolean; payload?: { payload?: EvolutionPoint }[]; currency: string }) {
  const point = payload?.[0]?.payload
  if (!active || !point) return null
  return <div className="max-w-xs rounded-xl border border-slate-200 bg-white p-3 text-xs shadow-lg"><p className="font-semibold text-slate-800">{point.date}</p><p className="mt-2 text-slate-600">Capital neto: {money(point.netInvested, currency)}</p><p className="mt-1 text-emerald-700">Valor estimado: {money(point.marketValue, currency)}</p>{point.unvaluedPositions > 0 && <p className="mt-1 text-amber-700">{point.unvaluedPositions} posiciones sin valorar.</p>}</div>
}
