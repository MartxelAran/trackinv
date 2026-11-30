import { useEffect, useMemo, useState } from 'react'
import { AlertTriangle, ChartNoAxesCombined, CircleHelp, Coins, PieChart, Wallet } from 'lucide-react'
import { Link } from 'react-router-dom'
import { getPortfolioAnalysis } from '../services/portfolioService'
import { getImportErrorMessage } from '../services/importService'
import type { PortfolioAnalysis } from '../types/portfolio'

const typeNames: Record<string, string> = {
  FUND: 'Fondos', ETF: 'ETF', STOCK: 'Acciones', CRYPTO: 'Criptoactivos', OTHER: 'Otros',
}

export default function Analysis() {
  const [analysis, setAnalysis] = useState<PortfolioAnalysis | null>(null)
  const [currency, setCurrency] = useState('')
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    let active = true
    getPortfolioAnalysis()
      .then((data) => {
        if (!active) return
        setAnalysis(data)
        setCurrency((current) => current || data.currencies[0]?.currency || '')
      })
      .catch((requestError: unknown) => { if (active) setError(getImportErrorMessage(requestError)) })
      .finally(() => { if (active) setLoading(false) })
    return () => { active = false }
  }, [])

  const totals = analysis?.currencies.find((item) => item.currency === currency)
  const positions = useMemo(() => analysis?.positions.filter((position) => position.currency === currency
    && (position.quantity > 0 || position.purchases > 0 || position.saleProceeds > 0 || position.dividends > 0)) ?? [], [analysis, currency])
  const valuationAvailable = !!totals && totals.unvaluedPositions === 0 && totals.quantitiesComplete

  return (
    <main className="space-y-6 p-5 sm:p-8">
      <section className="flex flex-wrap items-end justify-between gap-4">
        <div>
          <h2 className="text-xl font-bold text-slate-900">Análisis de inversiones</h2>
          <p className="mt-1 text-sm text-slate-500">Valoración actual, rendimiento acumulado y distribución de cartera.</p>
        </div>
        {!!analysis?.currencies.length && (
          <label className="flex items-center gap-2 text-sm text-slate-600">
            Divisa
            <select value={currency} onChange={(event) => setCurrency(event.target.value)} className="rounded-lg border border-slate-200 bg-white px-3 py-2 font-medium text-slate-800 outline-none focus:border-emerald-500">
              {analysis.currencies.map((item) => <option key={item.currency} value={item.currency}>{item.currency}</option>)}
            </select>
          </label>
        )}
      </section>

      {error && <div role="alert" className="rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-800">No se pudo cargar el análisis: {error}</div>}
      {loading ? <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">{[0, 1, 2, 3].map((item) => <div key={item} className="h-32 animate-pulse rounded-2xl bg-white" />)}</div>
        : !analysis?.currencies.length ? <div className="rounded-2xl border border-slate-200 bg-white p-8 text-center text-sm text-slate-500">Añade activos y operaciones para ver el análisis de cartera.</div>
          : <>
            {totals && <>
              <section className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
                <Metric title="Valor estimado de posiciones" value={money(totals.marketValue, currency)} detail={`${totals.valuedPositions} posiciones con referencia de mercado`} icon={<Wallet size={18} />} />
                <Metric title="Compras acumuladas" value={money(totals.purchases, currency)} detail="Importes netos registrados" icon={<Coins size={18} />} />
                <Metric title="Ganancia / pérdida estimada" value={valuationAvailable ? money(totals.gainLoss, currency) : 'Incompleto'} detail={valuationAvailable ? 'Incluye ventas y dividendos' : `${totals.unvaluedPositions} posiciones sin referencia disponible`} icon={<ChartNoAxesCombined size={18} />} positive={valuationAvailable ? totals.gainLoss >= 0 : undefined} />
                <Metric title="Rendimiento acumulado estimado" value={valuationAvailable && totals.simpleReturnPercent !== null ? `${formatNumber(totals.simpleReturnPercent)}%` : '—'} detail="Cálculo simple; no pondera fechas de aportación" icon={<PieChart size={18} />} positive={valuationAvailable && totals.simpleReturnPercent !== null ? totals.simpleReturnPercent >= 0 : undefined} />
              </section>

              {(totals.unvaluedPositions > 0 || !totals.quantitiesComplete) && (
                <div className="flex items-start gap-3 rounded-xl border border-amber-200 bg-amber-50 p-4 text-sm text-amber-900">
                  <AlertTriangle size={18} className="mt-0.5 shrink-0" />
                  <p>
                    {totals.unvaluedPositions > 0 && `${totals.unvaluedPositions} posiciones abiertas no tienen una cotización disponible. `}
                    {!totals.quantitiesComplete && 'Faltan cantidades en algunas operaciones. '}
                    El resultado total queda incompleto mientras falte alguna valoración o cantidad.
                  </p>
                </div>
              )}

              <section className="grid gap-5 xl:grid-cols-2">
                <Breakdown title="Distribución por tipo de activo" rows={analysis.byAssetType.filter((row) => row.currency === currency).map((row) => ({ ...row, category: typeNames[row.category] ?? row.category }))} currency={currency} />
                <Breakdown title="Distribución por plataforma" rows={analysis.byPlatform.filter((row) => row.currency === currency)} currency={currency} />
              </section>

              <section className="overflow-hidden rounded-2xl border border-slate-200 bg-white">
                <div className="border-b border-slate-100 px-5 py-4 sm:px-6">
                  <h3 className="font-semibold text-slate-900">Rendimiento por activo</h3>
                  <p className="mt-1 text-sm text-slate-500">Valor estimado según la referencia de mercado, capital aportado y resultado acumulado en {currency}.</p>
                </div>
                {positions.length === 0 ? <p className="p-6 text-sm text-slate-500">No hay operaciones para mostrar en esta divisa.</p> : <div className="overflow-x-auto">
                  <table className="w-full min-w-[760px] text-left text-sm">
                    <thead className="bg-slate-50 text-xs uppercase tracking-wide text-slate-500"><tr>
                      <th className="px-5 py-3 font-medium">Activo</th><th className="px-5 py-3 text-right font-medium">Unidades</th><th className="px-5 py-3 text-right font-medium">Valor actual</th><th className="px-5 py-3 text-right font-medium">Compras</th><th className="px-5 py-3 text-right font-medium">Ganancia / pérdida</th>
                    </tr></thead>
                    <tbody className="divide-y divide-slate-100">{positions.map((position) => {
                      const rowComplete = position.valued && position.quantityComplete
                      return <tr key={position.assetId} className="hover:bg-slate-50/70">
                        <td className="px-5 py-4"><Link to={`/portfolio?assetId=${position.assetId}`} className="font-medium text-slate-800 hover:text-emerald-700">{position.assetName}</Link><p className="mt-1 text-xs text-slate-500">{position.platform} · {typeNames[position.assetType] ?? position.assetType}</p></td>
                        <td className="px-5 py-4 text-right tabular-nums text-slate-700">{formatNumber(position.quantity)}</td>
                        <td className="px-5 py-4 text-right tabular-nums text-slate-700">{position.valued ? money(position.marketValue, currency) : 'Sin referencia'}</td>
                        <td className="px-5 py-4 text-right tabular-nums text-slate-700">{money(position.purchases, currency)}</td>
                        <td className={`px-5 py-4 text-right font-semibold tabular-nums ${rowComplete ? (position.gainLoss >= 0 ? 'text-emerald-700' : 'text-rose-700') : 'text-slate-400'}`}>{rowComplete ? money(position.gainLoss, currency) : 'Incompleto'}</td>
                      </tr>
                    })}</tbody>
                  </table>
                </div>}
              </section>
              <p className="flex items-start gap-2 text-xs leading-5 text-slate-500"><CircleHelp size={15} className="mt-0.5 shrink-0" />Las cifras son estimaciones: se aplica el rendimiento del ETF de referencia a los precios de compra de las unidades que siguen en cartera; no se multiplica el precio bruto de ese ETF por tus unidades. El resultado acumulado es simple y no pondera las fechas de aportación. Las divisas se muestran por separado.</p>
            </>}
          </>}
    </main>
  )
}

function Metric({ title, value, detail, icon, positive }: { title: string; value: string; detail: string; icon: React.ReactNode; positive?: boolean }) {
  return <article className="rounded-2xl border border-slate-200 bg-white p-5">
    <div className="flex items-start justify-between gap-3"><div><p className="text-sm text-slate-500">{title}</p><p className={`mt-2 text-2xl font-bold tabular-nums ${positive === undefined ? 'text-slate-900' : positive ? 'text-emerald-700' : 'text-rose-700'}`}>{value}</p></div><div className="rounded-xl bg-emerald-50 p-2.5 text-emerald-700">{icon}</div></div>
    <p className="mt-3 text-xs text-slate-500">{detail}</p>
  </article>
}

function Breakdown({ title, rows, currency }: { title: string; rows: { category: string; marketValue: number; portfolioWeightPercent: number }[]; currency: string }) {
  const sorted = [...rows].sort((a, b) => b.marketValue - a.marketValue)
  return <article className="rounded-2xl border border-slate-200 bg-white p-5 sm:p-6">
    <h3 className="font-semibold text-slate-900">{title}</h3>
    <p className="mt-1 text-xs text-slate-500">Proporción del patrimonio valorado en {currency}</p>
    {sorted.length === 0 ? <p className="mt-6 text-sm text-slate-500">Sin posiciones valoradas para esta divisa.</p> : <div className="mt-6 space-y-5">{sorted.map((row) => <div key={row.category}>
      <div className="mb-2 flex items-center justify-between gap-3 text-sm"><span className="truncate text-slate-700">{row.category}</span><span className="shrink-0 text-right tabular-nums text-slate-600">{formatNumber(row.portfolioWeightPercent)}% · {money(row.marketValue, currency)}</span></div>
      <div className="h-2 overflow-hidden rounded-full bg-slate-100"><div className="h-full rounded-full bg-emerald-500" style={{ width: `${Math.min(100, Math.max(0, row.portfolioWeightPercent))}%` }} /></div>
    </div>)}</div>}
  </article>
}

function money(value: number, currency: string) { return new Intl.NumberFormat('es-ES', { style: 'currency', currency }).format(value) }
function formatNumber(value: number) { return new Intl.NumberFormat('es-ES', { maximumFractionDigits: 2 }).format(value) }
