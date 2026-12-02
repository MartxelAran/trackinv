import { lazy, Suspense, useEffect, useRef, useState } from 'react'
import { LoaderCircle } from 'lucide-react'
import { getMarketHistory, getTransactionsByAsset, updateAsset } from '../../services/portfolioService'
import { getImportErrorMessage } from '../../services/importService'
import type { Asset, InvestmentTransaction, MarketHistory } from '../../types/portfolio'
import SymbolSearch from '../SymbolSearch'

const MarketPriceChart = lazy(() => import('../dashboard/MarketPriceChart'))

export default function AssetMarketPanel({ asset, onClose, onUpdated }: {
  asset: Asset
  onClose: () => void
  onUpdated: (asset: Asset) => void
}) {
  const [marketSymbol, setMarketSymbol] = useState(asset.marketSymbol ?? '')
  const [chartCurrency, setChartCurrency] = useState<'EUR' | 'USD'>(asset.currency === 'USD' ? 'USD' : 'EUR')
  const [marketHistory, setMarketHistory] = useState<MarketHistory | null>(null)
  const [assetTransactions, setAssetTransactions] = useState<InvestmentTransaction[]>([])
  const [marketLoading, setMarketLoading] = useState(Boolean(asset.marketSymbol))
  const [marketError, setMarketError] = useState<string | null>(null)
  const [savingSymbol, setSavingSymbol] = useState(false)
  const saving = useRef(false)

  useEffect(() => {
    if (!asset.marketSymbol) return
    let active = true
    Promise.all([getMarketHistory(asset.id, chartCurrency), getTransactionsByAsset(asset.id)])
      .then(([marketResult, transactionResult]) => {
        if (active) { setMarketHistory(marketResult); setAssetTransactions(transactionResult) }
      })
      .catch((requestError: unknown) => { if (active) setMarketError(getImportErrorMessage(requestError)) })
      .finally(() => { if (active) setMarketLoading(false) })
    return () => { active = false }
  }, [asset.id, asset.marketSymbol, chartCurrency])

  function resetMarket(loading: boolean) {
    setMarketHistory(null); setAssetTransactions([]); setMarketError(null); setMarketLoading(loading)
  }

  function changeCurrency(currency: 'EUR' | 'USD') {
    if (currency === chartCurrency) return
    resetMarket(Boolean(asset.marketSymbol))
    setChartCurrency(currency)
  }

  async function saveMarketSymbol() {
    if (saving.current) return
    saving.current = true; setSavingSymbol(true); setMarketError(null)
    try {
      const updated = await updateAsset(asset.id, {
        name: asset.name, identifier: asset.identifier, assetType: asset.assetType,
        platform: asset.platform, currency: asset.currency, marketSymbol: marketSymbol.trim() || null,
      })
      setMarketSymbol(updated.marketSymbol ?? '')
      if (updated.marketSymbol !== asset.marketSymbol) resetMarket(Boolean(updated.marketSymbol))
      // Updating an inactive asset must not change the active URL or reopen its panel.
      onUpdated(updated)
    } catch (requestError) { setMarketError(getImportErrorMessage(requestError)) }
    finally { saving.current = false; setSavingSymbol(false) }
  }

  const symbolUnchanged = (marketSymbol.trim() || null) === (asset.marketSymbol ?? null)
  const goldAssetUsesAppleTicker = /gold|oro/i.test(asset.name) && marketSymbol.trim().toUpperCase() === 'AAPL'

  return (
    <section className="overflow-hidden surface" aria-label={`Mercado de ${asset.name}`}>
      <div className="flex flex-wrap items-start justify-between gap-3 border-b border-slate-100 px-5 py-4 sm:px-6">
        <div>
          <h3 className="font-semibold text-slate-900">Mercado de {asset.name}</h3>
          <p className="mt-1 text-sm text-slate-500">Elige un símbolo de mercado equivalente si el producto exacto no está disponible.</p>
        </div>
        <button type="button" onClick={onClose} className="rounded-lg border border-slate-200 px-3 py-1.5 text-sm text-slate-600 hover:bg-slate-50">Cerrar</button>
      </div>
      <div className="space-y-4 p-5 sm:p-6">
        <SymbolSearch disabled={savingSymbol} onSelect={(result) => setMarketSymbol(result.marketSymbol)} />
        <div className="flex flex-col gap-2 sm:flex-row">
          <label className="min-w-0 flex-1">
            <span className="mb-1 block text-xs font-medium text-slate-600">Símbolo de mercado de Twelve Data</span>
            <input value={marketSymbol} disabled={savingSymbol} maxLength={100} onChange={(event) => setMarketSymbol(event.target.value)} placeholder="Ej.: VWCE:XETR o BTC/USD" className="w-full rounded-lg border border-slate-200 px-3 py-2 text-sm outline-none focus:border-emerald-500 focus:ring-2 focus:ring-emerald-100" />
            <span className="mt-1 block text-xs text-slate-500">Referencia guardada para este activo: <strong className="font-semibold text-slate-700">{asset.marketSymbol || 'ninguna'}</strong></span>
          </label>
          <button type="button" disabled={savingSymbol || symbolUnchanged} onClick={() => void saveMarketSymbol()} className="self-end rounded-lg bg-emerald-600 px-4 py-2 text-sm font-semibold text-white hover:bg-emerald-700 disabled:opacity-50">
            {savingSymbol ? 'Comprobando y guardando…' : symbolUnchanged && asset.marketSymbol ? 'Guardada' : 'Guardar referencia'}
          </button>
        </div>
        {goldAssetUsesAppleTicker && <p role="alert" className="rounded-lg border border-amber-200 bg-amber-50 p-3 text-sm text-amber-900">AAPL corresponde a Apple, no al oro. Para una referencia de oro puedes usar, por ejemplo, GLD o IAU; comprueba que el símbolo esté disponible en Twelve Data antes de guardarlo.</p>}
        <div className="flex flex-wrap items-center gap-2">
          <span className="mr-1 text-xs font-medium text-slate-600">Ver cotizaciones en</span>
          {(['EUR', 'USD'] as const).map((currency) => (
            <button key={currency} type="button" aria-pressed={chartCurrency === currency} onClick={() => changeCurrency(currency)} className={`rounded-lg px-3 py-1.5 text-xs font-semibold transition ${chartCurrency === currency ? 'bg-slate-900 text-white' : 'border border-slate-200 bg-white text-slate-600 hover:border-emerald-300 hover:text-emerald-700'}`}>
              {currency === 'EUR' ? '€ EUR' : '$ USD'}
            </button>
          ))}
        </div>
        {!asset.marketSymbol && <p className="text-xs text-slate-500">Introduce y guarda un ticker antes de consultar la curva. Puedes elegir un ETF parecido que siga el mismo índice o activo.</p>}
        {marketError && <p role="alert" className="rounded-lg border border-red-200 bg-red-50 p-3 text-sm text-red-800">{marketError}</p>}
        {!marketLoading && marketHistory?.warnings?.map((warning) => <p key={warning} role="status" className="rounded-lg border border-amber-200 bg-amber-50 p-3 text-sm leading-6 text-amber-900">{warning}</p>)}
        {marketLoading && <p className="flex items-center gap-2 text-sm text-slate-500"><LoaderCircle className="animate-spin" size={16} /> Cargando precios de mercado…</p>}
        {!marketLoading && marketHistory && marketHistory.prices.length === 0 && <p className="text-sm text-slate-500">El proveedor no devolvió precios para este símbolo.</p>}
        {!marketLoading && marketHistory && marketHistory.prices.length > 0 && (
          <Suspense fallback={<p className="text-sm text-slate-500">Preparando gráfico…</p>}>
            <MarketPriceChart key={asset.id} prices={marketHistory.prices} transactions={assetTransactions} currency={marketHistory.currency} sourceCurrency={marketHistory.sourceCurrency} marketName={marketHistory.marketName} exchange={marketHistory.exchange} latestDate={marketHistory.latestDate} latestClose={marketHistory.latestClose} dailyChange={marketHistory.dailyChange} dailyChangePercent={marketHistory.dailyChangePercent} transactionCurrency={asset.currency} symbol={marketHistory.marketSymbol} />
          </Suspense>
        )}
      </div>
    </section>
  )
}
