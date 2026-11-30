import { useEffect, useMemo, useState } from 'react'
import { Activity, Building2, ChartNoAxesCombined, CircleHelp, Layers3, Wallet } from 'lucide-react'
import { Link } from 'react-router-dom'
import SummaryCard from '../components/dashboard/SummaryCard'
import { getAssets, getPortfolioSummary, getTransactions } from '../services/portfolioService'
import { getImportErrorMessage } from '../services/importService'
import type { Asset, InvestmentTransaction, InvestmentTransactionType, PortfolioSummary } from '../types/portfolio'

const typeLabels: Record<InvestmentTransactionType, string> = {
  BUY: 'Compra',
  SELL: 'Venta',
  DIVIDEND: 'Dividendo',
  FEE: 'Comisión',
}

const typeColors: Record<InvestmentTransactionType, string> = {
  BUY: 'bg-emerald-50 text-emerald-700',
  SELL: 'bg-rose-50 text-rose-700',
  DIVIDEND: 'bg-blue-50 text-blue-700',
  FEE: 'bg-amber-50 text-amber-700',
}

const assetTypeLabels: Record<Asset['assetType'], string> = {
  FUND: 'Fondos',
  ETF: 'ETF',
  STOCK: 'Acciones',
  CRYPTO: 'Criptoactivos',
  OTHER: 'Otros',
}

export default function Dashboard() {
  const [assets, setAssets] = useState<Asset[]>([])
  const [transactions, setTransactions] = useState<InvestmentTransaction[]>([])
  const [portfolioSummary, setPortfolioSummary] = useState<PortfolioSummary | null>(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    let active = true
    Promise.all([getAssets(), getTransactions(), getPortfolioSummary()])
      .then(([assetRows, transactionRows, summary]) => {
        if (active) {
          setAssets(assetRows)
          setTransactions(transactionRows)
          setPortfolioSummary(summary)
        }
      })
      .catch((requestError: unknown) => {
        if (active) setError(getImportErrorMessage(requestError))
      })
      .finally(() => {
        if (active) setLoading(false)
      })
    return () => { active = false }
  }, [])

  const platformCount = useMemo(
    () => new Set(assets.map((asset) => asset.platform)).size,
    [assets],
  )
  const estimatedCount = useMemo(
    () => transactions.filter((transaction) => transaction.totalAmountEstimated).length,
    [transactions],
  )
  const assetTypeCounts = useMemo(() => {
    const counts = new Map<Asset['assetType'], number>()
    for (const asset of assets) counts.set(asset.assetType, (counts.get(asset.assetType) ?? 0) + 1)
    return [...counts.entries()].sort((left, right) => right[1] - left[1])
  }, [assets])
  const recentTransactions = transactions.slice(0, 6)

  return (
    <main className="space-y-7 p-5 sm:p-8">
      <section className="flex flex-wrap items-end justify-between gap-3">
        <div>
          <h2 className="text-xl font-bold text-slate-900">Resumen de cartera</h2>
          <p className="mt-1 text-sm text-slate-500">Datos actuales de activos y operaciones registrados.</p>
        </div>
        <Link to="/transactions" className="text-sm font-semibold text-emerald-700 hover:text-emerald-800">
          Ver operaciones <span aria-hidden="true">→</span>
        </Link>
      </section>

      {error && (
        <div role="alert" className="rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-800">
          No se pudieron cargar los datos: {error}
        </div>
      )}

      {loading ? (
        <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
          {[0, 1, 2, 3].map((item) => <div key={item} className="h-32 animate-pulse rounded-2xl bg-white" />)}
        </div>
      ) : (
        <section className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
          <SummaryCard title="Activos" value={String(assets.length)} description="En tus plataformas" icon={<Wallet size={19} />} />
          <SummaryCard title="Operaciones" value={String(transactions.length)} description="Registradas en el historial" icon={<Activity size={19} />} />
          <SummaryCard title="Plataformas" value={String(platformCount)} description="Con activos registrados" icon={<Building2 size={19} />} />
          <SummaryCard title="Importes estimados" value={String(estimatedCount)} description="Órdenes MyInvestor pendientes de importe final" icon={<CircleHelp size={19} />} />
        </section>
      )}

      <section className="grid gap-5 xl:grid-cols-[minmax(0,1.5fr)_minmax(300px,1fr)]">
        <div className="rounded-2xl border border-slate-200 bg-white p-5 sm:p-6">
          <div className="mb-5 flex items-start justify-between gap-3">
            <div>
              <h3 className="font-semibold text-slate-900">Capital neto aportado</h3>
              <p className="mt-1 text-sm text-slate-500">Compras menos ingresos por ventas, según el historial importado</p>
            </div>
            <div className="rounded-xl bg-emerald-50 p-2.5 text-emerald-700"><Wallet size={19} /></div>
          </div>
          {loading ? <p className="text-sm text-slate-400">Calculando…</p> : portfolioSummary?.totalsByCurrency.length ? (
            <div className="space-y-3">
              {portfolioSummary.totalsByCurrency.map((total) => (
                <div key={total.currency} className="flex items-center justify-between gap-3 rounded-xl bg-slate-50 px-4 py-3">
                  <div>
                    <p className="text-xs text-slate-500">Neto en {total.currency}</p>
                    <p className="mt-1 text-xl font-bold tabular-nums text-slate-900">{formatCurrency(total.netInvested, total.currency)}</p>
                  </div>
                  <div className="text-right text-xs text-slate-500">
                    <p>Compras <span className="font-medium tabular-nums text-slate-700">{formatCurrency(total.purchases, total.currency)}</span></p>
                    <p className="mt-1">Ventas <span className="font-medium tabular-nums text-slate-700">{formatCurrency(total.saleProceeds, total.currency)}</span></p>
                  </div>
                </div>
              ))}
            </div>
          ) : <p className="text-sm text-slate-500">Todavía no hay compras o ventas registradas.</p>}
          <div className="mt-4 flex items-start gap-2 border-t border-slate-100 pt-4 text-xs leading-5 text-slate-500">
            <CircleHelp className="mt-0.5 shrink-0 text-amber-600" size={15} />
            <p>El patrimonio actual requiere precios de mercado, que aún no están conectados. El capital neto aportado no representa la valoración ni la rentabilidad de la cartera.</p>
          </div>
        </div>

        <div className="rounded-2xl border border-slate-200 bg-white p-5 sm:p-6">
          <div className="mb-5 flex items-center gap-3">
            <div className="rounded-xl bg-slate-100 p-2.5 text-slate-700"><Layers3 size={19} /></div>
            <div>
              <h3 className="font-semibold text-slate-900">Activos por tipo</h3>
              <p className="mt-1 text-xs text-slate-500">Recuento de activos, no valor de mercado</p>
            </div>
          </div>
          {loading ? <p className="text-sm text-slate-400">Cargando…</p> : assetTypeCounts.length === 0 ? (
            <p className="text-sm text-slate-500">Aún no hay activos.</p>
          ) : (
            <div className="space-y-4">
              {assetTypeCounts.map(([type, count]) => (
                <div key={type}>
                  <div className="mb-1.5 flex justify-between text-sm">
                    <span className="text-slate-700">{assetTypeLabels[type]}</span>
                    <span className="font-medium tabular-nums text-slate-900">{count}</span>
                  </div>
                  <div className="h-2 overflow-hidden rounded-full bg-slate-100">
                    <div className="h-full rounded-full bg-emerald-500" style={{ width: `${(count / assets.length) * 100}%` }} />
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>
      </section>

      <section className="overflow-hidden rounded-2xl border border-slate-200 bg-white">
        <div className="flex flex-wrap items-center justify-between gap-3 border-b border-slate-100 px-5 py-4 sm:px-6">
          <div>
            <h3 className="font-semibold text-slate-900">Mis posiciones</h3>
            <p className="mt-1 text-sm text-slate-500">Unidades netas calculadas a partir de compras y ventas</p>
          </div>
          <Link to="/portfolio" className="text-sm font-semibold text-emerald-700 hover:text-emerald-800">Ver portfolio</Link>
        </div>
        {loading ? <p className="p-6 text-sm text-slate-400">Calculando posiciones…</p> : (() => {
          const positions = portfolioSummary?.positions.filter((position) => position.quantity > 0) ?? []
          return positions.length === 0 ? <p className="p-6 text-sm text-slate-500">No hay posiciones abiertas en las operaciones registradas.</p> : (
            <div className="divide-y divide-slate-100">
              {positions.map((position) => (
                <div key={position.assetId} className="flex flex-wrap items-center justify-between gap-3 px-5 py-4 sm:px-6">
                  <div className="min-w-0">
                    <Link to={`/portfolio?assetId=${position.assetId}`} className="flex items-center gap-2 text-left font-medium text-slate-800 hover:text-emerald-700 focus-visible:outline-2 focus-visible:outline-emerald-600">
                      <span className="truncate">{position.assetName}</span><ChartNoAxesCombined size={15} className="shrink-0 text-emerald-600" />
                    </Link>
                    <p className="mt-1 text-xs text-slate-500">{position.platform} · {formatQuantity(position.quantity)} {position.quantityComplete ? 'unidades' : 'unidades conocidas'}</p>
                  </div>
                  <div className="text-right">
                    <p className="text-xs text-slate-500">Capital neto aportado</p>
                    <p className="mt-1 font-semibold tabular-nums text-slate-900">{formatCurrency(position.netInvested, position.currency)}</p>
                    {position.estimatedAmountsIncluded && <p className="mt-0.5 text-xs text-amber-700">Incluye importes estimados</p>}
                  </div>
                </div>
              ))}
            </div>
          )
        })()}
      </section>

      <section className="overflow-hidden rounded-2xl border border-slate-200 bg-white">
        <div className="flex flex-wrap items-center justify-between gap-3 border-b border-slate-100 px-5 py-4 sm:px-6">
          <div>
            <h3 className="font-semibold text-slate-900">Operaciones recientes</h3>
            <p className="mt-1 text-sm text-slate-500">Últimos movimientos guardados</p>
          </div>
          <Link to="/transactions" className="text-sm font-semibold text-emerald-700 hover:text-emerald-800">Ver todas</Link>
        </div>
        {!loading && recentTransactions.length === 0 ? (
          <p className="p-6 text-sm text-slate-500">No hay operaciones registradas todavía.</p>
        ) : (
          <div className="divide-y divide-slate-100">
            {recentTransactions.map((transaction) => (
              <div key={transaction.id} className="flex flex-wrap items-center justify-between gap-3 px-5 py-4 sm:px-6">
                <div className="min-w-0">
                  <p className="truncate font-medium text-slate-800">{transaction.assetName}</p>
                  <div className="mt-1 flex flex-wrap items-center gap-2 text-xs text-slate-500">
                    <span>{formatDate(transaction.date)}</span>
                    <span aria-hidden="true">·</span>
                    <span className={`rounded-full px-2 py-0.5 font-medium ${typeColors[transaction.type]}`}>{typeLabels[transaction.type]}</span>
                    {transaction.dateIsOrderDate && <span className="text-amber-700">Fecha de orden</span>}
                  </div>
                </div>
                <div className="text-right">
                  <p className="font-semibold tabular-nums text-slate-900">{formatMoney(transaction.totalAmount, transaction.assetId, assets)}</p>
                  {transaction.totalAmountEstimated && <p className="mt-0.5 text-xs text-amber-700">Importe estimado</p>}
                </div>
              </div>
            ))}
          </div>
        )}
      </section>
    </main>
  )
}

function formatDate(value: string) {
  const [year, month, day] = value.split('-')
  return `${day}/${month}/${year}`
}

function formatMoney(value: number, assetId: number, assets: Asset[]) {
  const currency = assets.find((asset) => asset.id === assetId)?.currency ?? 'EUR'
  return new Intl.NumberFormat('es-ES', { style: 'currency', currency }).format(value)
}

function formatCurrency(value: number, currency: string) {
  return new Intl.NumberFormat('es-ES', { style: 'currency', currency }).format(value)
}

function formatQuantity(value: number) {
  return new Intl.NumberFormat('es-ES', { maximumFractionDigits: 8 }).format(value)
}

