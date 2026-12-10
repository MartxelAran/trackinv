import { useEffect, useMemo, useState } from 'react'
import { Activity, Building2, CalendarDays, CircleHelp, Layers3, Plus, Target, Wallet } from 'lucide-react'
import { Link } from 'react-router-dom'
import AssetAvatar from '../components/AssetAvatar'
import SummaryCard from '../components/dashboard/SummaryCard'
import DashboardPositions from '../components/dashboard/DashboardPositions'
import { getAssets, getPortfolioSummary, getTransactions } from '../services/portfolioService'
import { getImportErrorMessage } from '../services/importService'
import type { Asset, InvestmentTransaction, InvestmentTransactionType, PortfolioSummary } from '../types/portfolio'

const typeLabels: Record<InvestmentTransactionType, string> = { BUY: 'Compra', SELL: 'Venta', DIVIDEND: 'Dividendo', FEE: 'Comisión' }
const typeColors: Record<InvestmentTransactionType, string> = {
  BUY: 'bg-emerald-50 text-emerald-700', SELL: 'bg-rose-50 text-rose-700',
  DIVIDEND: 'bg-blue-50 text-blue-700', FEE: 'bg-amber-50 text-amber-700',
}
const assetTypeLabels: Record<Asset['assetType'], string> = { FUND: 'Fondos', ETF: 'ETF', STOCK: 'Acciones', CRYPTO: 'Criptoactivos', OTHER: 'Otros' }
const PREVIEW_SIZE = 2
const money = (value: number, currency: string) => new Intl.NumberFormat('es-ES', { style: 'currency', currency }).format(value)
const quantity = (value: number) => new Intl.NumberFormat('es-ES', { maximumFractionDigits: 8 }).format(value)

export default function Dashboard() {
  const [assets, setAssets] = useState<Asset[]>([])
  const [transactions, setTransactions] = useState<InvestmentTransaction[]>([])
  const [summary, setSummary] = useState<PortfolioSummary | null>(null)
  const [currency, setCurrency] = useState('')
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)
  useEffect(() => {
    let active = true
    Promise.all([getAssets(), getTransactions(), getPortfolioSummary()])
      .then(([assetRows, transactionRows, portfolio]) => {
        if (active) { setAssets(assetRows); setTransactions(transactionRows); setSummary(portfolio) }
      })
      .catch(failure => { if (active) setError(getImportErrorMessage(failure)) })
      .finally(() => { if (active) setLoading(false) })
    return () => { active = false }
  }, [])
  const platformCount = useMemo(() => new Set(assets.map(asset => asset.platform)).size, [assets])
  const estimatedCount = transactions.filter(row => row.totalAmountEstimated).length
  const assetTypeCounts = useMemo(() => {
    const counts = new Map<Asset['assetType'], number>()
    assets.forEach(asset => counts.set(asset.assetType, (counts.get(asset.assetType) ?? 0) + 1))
    return [...counts.entries()].sort((a, b) => b[1] - a[1])
  }, [assets])
  const totals = summary?.totalsByCurrency ?? []
  const total = totals.find(row => row.currency === currency) ?? totals[0]
  const positions = summary?.positions.filter(row => row.quantity > 0) ?? []
  const visiblePositions = positions.slice(0, PREVIEW_SIZE)
  const recent = transactions.slice(0, PREVIEW_SIZE)

  return <main className="dashboard-overview" data-state={error ? 'error' : 'ready'}>
    <div className="dashboard-heading flex flex-wrap items-center justify-between gap-3">
      <div><h1 className="text-[24px] font-semibold tracking-[-0.04em] text-slate-900">Resumen de cartera</h1><p className="mt-1 text-xs text-slate-500">Lo esencial de tus inversiones, de un vistazo.</p></div>
      <Link to="/import" className="primary-action"><Plus size={16} />Añadir operación</Link>
    </div>
    {error ? <div role="alert" className="rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-800">No se pudieron cargar los datos: {error}</div> : <>
      <section className="dashboard-top">
        <div data-tour-target="dashboard-capital" className="portfolio-hero flex min-w-0 flex-col justify-between gap-2 p-4 sm:px-5">
          <div className="relative z-10 flex items-center justify-between gap-3"><p className="text-[10px] font-medium uppercase tracking-[0.15em] text-emerald-100/80">Capital neto registrado</p>
            {totals.length > 1 ? <label className="text-xs"><span className="sr-only">Divisa del capital</span><select value={total?.currency ?? ''} onChange={event => setCurrency(event.target.value)} className="rounded-lg border border-white/20 bg-white px-2 py-1 text-xs font-medium text-slate-800">{totals.map(row => <option key={row.currency}>{row.currency}</option>)}</select></label> : <span className="text-[10px] font-medium text-emerald-100/80">{total?.currency ?? ''}</span>}
          </div>
          <div className="relative z-10">
            {loading ? <div className="h-10 w-48 animate-pulse rounded-lg bg-white/10" /> : total ? <><p className="dashboard-capital break-words text-[32px] font-medium leading-tight tracking-[-0.045em] tabular-nums text-white sm:text-[38px]">{money(total.netInvested, total.currency)}</p><p className="mt-1 text-[10px] leading-5 text-emerald-100/80">Compras {money(total.purchases, total.currency)} · Ventas {money(total.saleProceeds, total.currency)}</p></> : <p className="text-xl font-medium text-white">Empieza con tu primera inversión.</p>}
          </div>
          <div className="relative z-10 flex items-center justify-between gap-3 border-t border-white/10 pt-2"><p className="max-w-sm text-[10px] leading-4 text-emerald-100/80">Compras menos ventas. No es el valor de mercado ni la rentabilidad.</p><Link to="/analysis" className="inline-flex shrink-0 items-center gap-1 text-[11px] font-medium text-white">Ver análisis</Link></div>
        </div>
        <div className="surface flex min-w-0 flex-col gap-2 p-4"><div className="flex items-center justify-between"><div><h2 className="text-sm font-semibold text-slate-900">En tu cartera</h2><p className="mt-1 text-[10px] text-slate-500">Recuento de activos, no valor de mercado.</p></div><Layers3 size={18} className="text-slate-500" /></div>
          <div className="grid flex-1 grid-cols-2 content-center gap-1.5">{loading ? <p className="text-xs text-slate-500">Cargando…</p> : assetTypeCounts.length ? assetTypeCounts.map(([type, count]) => <div key={type} className="flex min-w-0 items-center justify-between gap-2 rounded-lg bg-slate-50 px-3 py-1"><span className="truncate text-[11px] text-slate-600" title={assetTypeLabels[type]}>{assetTypeLabels[type]}</span><span className="text-xs font-semibold tabular-nums text-slate-900">{count}</span></div>) : <p className="col-span-2 text-xs text-slate-500">Aún no hay activos.</p>}</div>
        </div>
      </section>
      <section className="dashboard-metrics grid grid-cols-2 gap-3 lg:grid-cols-4">
        {loading ? [0, 1, 2, 3].map(item => <div key={item} className="surface h-16 animate-pulse" />) : <>
          <SummaryCard compact title="Activos" value={String(assets.length)} description="En tus plataformas" icon={<Wallet size={18} />} />
          <SummaryCard compact title="Operaciones" value={String(transactions.length)} description="Movimientos registrados" icon={<Activity size={18} />} />
          <SummaryCard compact title="Plataformas" value={String(platformCount)} description="Brokers y entidades" icon={<Building2 size={18} />} />
          <SummaryCard compact title="Importes estimados" value={String(estimatedCount)} description="Operaciones pendientes de verificar" icon={<CircleHelp size={18} />} />
        </>}
      </section>
      <div className="dashboard-lists">
        <section className="surface dashboard-preview" aria-label="Resumen de posiciones">
          <div className="flex items-center justify-between gap-3 border-b border-slate-100 px-4 py-3"><h2 className="text-sm font-semibold text-slate-900">Mis posiciones</h2><DashboardPositions positions={positions} /></div>
          <div className="dashboard-preview-rows">
            {loading ? <p className="p-4 text-xs text-slate-500">Calculando posiciones…</p> : !positions.length ? <p className="p-4 text-xs text-slate-500">No hay posiciones abiertas en las operaciones registradas.</p> : visiblePositions.map(position => <div key={position.assetId} className="dashboard-preview-row">
              <AssetAvatar name={position.assetName} small />
              <div className="min-w-0 flex-1"><Link to={`/portfolio?assetId=${position.assetId}`} title={position.assetName} className="block truncate text-xs font-semibold text-slate-800 hover:text-emerald-700">{position.assetName}</Link><p className="mt-1 truncate text-[10px] text-slate-500" title={`${position.platform} · ${quantity(position.quantity)} ${position.quantityComplete ? 'unidades' : 'unidades conocidas'}`}>{position.platform} · {quantity(position.quantity)} {position.quantityComplete ? 'unidades' : 'unidades conocidas'}</p></div>
              <div className="shrink-0 text-right"><p className="text-xs font-semibold tabular-nums text-slate-900">{money(position.netInvested, position.currency)}</p><p className={`mt-1 text-[10px] ${position.estimatedAmountsIncluded ? 'text-amber-700' : 'text-slate-500'}`}>{position.estimatedAmountsIncluded ? 'Capital neto · estimado' : 'Capital neto'}</p></div>
            </div>)}
          </div>
          <p className="border-t border-slate-100 px-4 py-2 text-[10px] text-slate-500">{loading ? 'Consultando el historial' : `${visiblePositions.length} de ${positions.length} posiciones abiertas`}</p>
        </section>
        <section className="surface dashboard-preview" aria-label="Resumen de operaciones">
          <div className="flex items-center justify-between gap-3 border-b border-slate-100 px-4 py-3"><h2 className="text-sm font-semibold text-slate-900">Operaciones recientes</h2><Link to="/transactions" className="text-[11px] font-semibold text-emerald-700">Ver todas</Link></div>
          <div className="dashboard-preview-rows">
            {loading ? <p className="p-4 text-xs text-slate-500">Cargando operaciones…</p> : !recent.length ? <p className="p-4 text-xs text-slate-500">No hay operaciones registradas todavía.</p> : recent.map(transaction => <div key={transaction.id} className="dashboard-preview-row">
              <div className="min-w-0 flex-1"><p className="truncate text-xs font-semibold text-slate-800" title={transaction.assetName}>{transaction.assetName}</p><div className="mt-1 flex flex-wrap items-center gap-2 text-[10px]"><span className="text-slate-500">{transaction.date.split('-').reverse().join('/')}</span><span className={`rounded-full px-2 ${typeColors[transaction.type]}`}>{typeLabels[transaction.type]}</span>{transaction.dateIsOrderDate && <span className="text-amber-700">Fecha de orden</span>}</div></div>
              <div className="shrink-0 text-right"><p className="text-xs font-semibold tabular-nums text-slate-900">{money(transaction.totalAmount, assets.find(asset => asset.id === transaction.assetId)?.currency ?? 'EUR')}</p>{transaction.totalAmountEstimated && <p className="mt-1 text-[10px] text-amber-700">Importe estimado</p>}</div>
            </div>)}
          </div>
          <p className="border-t border-slate-100 px-4 py-2 text-[10px] text-slate-500">{loading ? 'Consultando el historial' : `${recent.length} de ${transactions.length} operaciones`}</p>
        </section>
      </div>
      <nav className="dashboard-shortcuts" aria-label="Acciones para tu cartera">
        <Link to="/planning"><Target size={14} />Objetivos y rebalanceo</Link>
        <Link to="/contributions"><CalendarDays size={14} />Aportaciones</Link>
        <Link to="/market-status"><Activity size={14} />Cotizaciones</Link>
      </nav>
    </>}
  </main>
}
