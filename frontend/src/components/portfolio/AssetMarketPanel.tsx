import { lazy, Suspense, useEffect, useId, useRef, useState } from 'react'
import { ChartNoAxesCombined, LoaderCircle, Settings2 } from 'lucide-react'
import { getMarketHistory, getTransactionsByAsset } from '../../services/portfolioService'
import { getImportErrorMessage } from '../../services/importService'
import type { Asset, InvestmentTransaction, MarketHistory } from '../../types/portfolio'
import AssetReferenceDialog from './AssetReferenceDialog'

const MarketPriceChart = lazy(() => import('../dashboard/MarketPriceChart'))

export default function AssetMarketPanel({ asset, initiallyConfigure, onUpdated }: {
  asset: Asset
  initiallyConfigure: boolean
  onUpdated: (asset: Asset) => void
}) {
  const titleId = useId()
  const chartHeading = useRef<HTMLHeadingElement>(null)
  const referenceTrigger = useRef<HTMLButtonElement>(null)
  const [referenceOpen, setReferenceOpen] = useState(initiallyConfigure)
  const [chartCurrency, setChartCurrency] = useState<'EUR' | 'USD'>(asset.currency === 'USD' ? 'USD' : 'EUR')
  const [marketHistory, setMarketHistory] = useState<MarketHistory | null>(null)
  const [assetTransactions, setAssetTransactions] = useState<InvestmentTransaction[]>([])
  const [marketLoading, setMarketLoading] = useState(Boolean(asset.marketSymbol))
  const [marketError, setMarketError] = useState<string | null>(null)
  const [revision, setRevision] = useState(0)

  useEffect(() => {
    if (!asset.marketSymbol) return
    const request = new AbortController()
    Promise.all([getMarketHistory(asset.id, chartCurrency, request.signal), getTransactionsByAsset(asset.id, request.signal)])
      .then(([marketResult, transactionResult]) => {
        if (!request.signal.aborted) {
          setMarketHistory(marketResult)
          setAssetTransactions(transactionResult)
        }
      })
      .catch((requestError: unknown) => {
        if (!request.signal.aborted) setMarketError(getImportErrorMessage(requestError))
      })
      .finally(() => { if (!request.signal.aborted) setMarketLoading(false) })
    return () => request.abort()
  }, [asset.id, asset.marketSymbol, chartCurrency, revision])

  function resetMarket(loading: boolean) {
    setMarketHistory(null)
    setAssetTransactions([])
    setMarketError(null)
    setMarketLoading(loading)
  }

  function changeCurrency(currency: 'EUR' | 'USD') {
    if (currency === chartCurrency) return
    resetMarket(true)
    setChartCurrency(currency)
  }

  function closeReference() {
    setReferenceOpen(false)
    requestAnimationFrame(() => referenceTrigger.current?.focus({ preventScroll: true }))
  }

  function referenceSaved(updated: Asset) {
    resetMarket(Boolean(updated.marketSymbol))
    setRevision(current => current + 1)
    onUpdated(updated)
    setReferenceOpen(false)
    requestAnimationFrame(() => chartHeading.current?.focus({ preventScroll: true }))
  }

  return (
    <section className="overflow-hidden surface" aria-labelledby={titleId}>
      <div className="flex flex-wrap items-center justify-between gap-x-4 gap-y-2 border-b border-slate-100 px-4 py-3 sm:px-6">
        <h2 id={titleId} ref={chartHeading} tabIndex={-1} className="text-lg font-semibold tracking-tight text-slate-900 focus:outline-none">
          Curva de precio
        </h2>
        {asset.marketSymbol && <div className="flex flex-wrap items-center gap-2">
          <div role="group" aria-label="Divisa de la curva" className="flex items-center gap-1 rounded-xl bg-slate-100 p-1">
            {(['EUR', 'USD'] as const).map(currency => (
              <button key={currency} type="button" aria-pressed={chartCurrency === currency} onClick={() => changeCurrency(currency)}
                className={`min-h-9 rounded-lg px-2.5 text-xs font-semibold ${chartCurrency === currency ? 'bg-white text-emerald-700 shadow-sm' : 'text-slate-600 hover:bg-slate-200'}`}>
                {currency}
              </button>
            ))}
          </div>
          <button ref={referenceTrigger} type="button" onClick={() => setReferenceOpen(true)} className="secondary-action" aria-haspopup="dialog">
            <Settings2 size={16} aria-hidden="true" /> Cambiar referencia
          </button>
        </div>}
      </div>
      <div className="space-y-4 p-4 sm:p-6">
        {!asset.marketSymbol && (
          <div className="grid justify-items-center gap-3 rounded-xl border border-dashed border-slate-300 bg-slate-50 p-6 text-center sm:p-10">
            <ChartNoAxesCombined size={25} aria-hidden="true" className="text-emerald-700" />
            <div>
              <p className="font-semibold text-slate-900">Este activo aún no tiene cotización</p>
              <p className="mt-1 text-sm text-slate-500">Vincula una referencia con histórico para ver la curva y tus operaciones sobre ella.</p>
            </div>
            <button ref={referenceTrigger} type="button" onClick={() => setReferenceOpen(true)} className="primary-action" aria-haspopup="dialog">
              Configurar cotización
            </button>
          </div>
        )}
        {marketError && <div className="space-y-2 rounded-lg border border-red-200 bg-red-50 p-3 text-sm text-red-800">
          <p role="alert">{marketError}</p>
          <button type="button" className="secondary-action" onClick={() => {
            resetMarket(true)
            setRevision(current => current + 1)
          }}>Reintentar</button>
        </div>}
        {!marketLoading && marketHistory?.warnings?.map(warning => <p key={warning} role="status" className="rounded-lg border border-amber-200 bg-amber-50 p-3 text-sm leading-6 text-amber-900">{warning}</p>)}
        {marketLoading && <p role="status" className="flex items-center gap-2 text-sm text-slate-500"><LoaderCircle className="animate-spin" size={16} aria-hidden="true" /> Cargando precios de mercado…</p>}
        {!marketLoading && marketHistory && marketHistory.prices.length === 0 && <p className="text-sm text-slate-500">El proveedor no devolvió precios para este símbolo.</p>}
        {!marketLoading && marketHistory && marketHistory.prices.length > 0 && (
          <Suspense fallback={<p role="status" className="text-sm text-slate-500">Preparando gráfico…</p>}>
            <MarketPriceChart prices={marketHistory.prices} transactions={assetTransactions} currency={marketHistory.currency}
              sourceCurrency={marketHistory.sourceCurrency} marketName={marketHistory.marketName} exchange={marketHistory.exchange}
              latestDate={marketHistory.latestDate} latestClose={marketHistory.latestClose} dailyChange={marketHistory.dailyChange}
              dailyChangePercent={marketHistory.dailyChangePercent} transactionCurrency={asset.currency} symbol={marketHistory.marketSymbol} chartFirst />
          </Suspense>
        )}
      </div>
      {referenceOpen && <AssetReferenceDialog asset={asset} onClose={closeReference} onSaved={referenceSaved} />}
    </section>
  )
}
