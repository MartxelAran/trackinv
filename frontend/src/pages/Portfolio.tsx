
import { lazy, Suspense, useEffect, useMemo, useState } from 'react'
import { AlertCircle, ChartNoAxesCombined, LoaderCircle, Search } from 'lucide-react'
import { useSearchParams } from 'react-router-dom'
import { getAssets, getMarketHistory, getTransactionsByAsset, updateAsset } from '../services/portfolioService'
import { getImportErrorMessage } from '../services/importService'
import type { Asset, InvestmentTransaction, MarketHistory } from '../types/portfolio'

const MarketPriceChart = lazy(() => import('../components/dashboard/MarketPriceChart'))

const assetTypeLabels: Record<Asset['assetType'], string> = {
  FUND: 'Fondo',
  ETF: 'ETF',
  STOCK: 'Acción',
  CRYPTO: 'Criptoactivo',
  OTHER: 'Otro',
}

export default function Portfolio() {
  const [assets, setAssets] = useState<Asset[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)
  const [search, setSearch] = useState('')
  const [typeFilter, setTypeFilter] = useState<Asset['assetType'] | 'ALL'>('ALL')
  const [platformFilter, setPlatformFilter] = useState('ALL')
  const [selectedAsset, setSelectedAsset] = useState<Asset | null>(null)
  const [marketSymbol, setMarketSymbol] = useState('')
  const [chartCurrency, setChartCurrency] = useState<'EUR' | 'USD'>('EUR')
  const [marketHistory, setMarketHistory] = useState<MarketHistory | null>(null)
  const [assetTransactions, setAssetTransactions] = useState<InvestmentTransaction[]>([])
  const [marketLoading, setMarketLoading] = useState(false)
  const [marketError, setMarketError] = useState<string | null>(null)
  const [savingSymbol, setSavingSymbol] = useState(false)
  const [searchParams] = useSearchParams()

  useEffect(() => {
    let active = true
    getAssets()
      .then((result) => {
        if (active) setAssets(result)
      })
      .catch((requestError: unknown) => {
        if (active) setError(getImportErrorMessage(requestError))
      })
      .finally(() => {
        if (active) setLoading(false)
      })
    return () => { active = false }
  }, [])

  const requestedAssetId = searchParams.get('assetId')
  useEffect(() => {
    if (!requestedAssetId || assets.length === 0) return
    const asset = assets.find((item) => item.id === Number(requestedAssetId))
    if (asset && selectedAsset?.id !== asset.id) {
      setSelectedAsset(asset)
      setMarketSymbol(asset.marketSymbol ?? '')
      setChartCurrency(asset.currency === 'USD' ? 'USD' : 'EUR')
    }
  }, [assets, requestedAssetId, selectedAsset?.id])

  useEffect(() => {
    if (!selectedAsset?.marketSymbol) {
      setMarketHistory(null)
      setAssetTransactions([])
      setMarketLoading(false)
      setMarketError(null)
      return
    }
    let active = true
    setMarketLoading(true)
    setMarketError(null)
    Promise.all([getMarketHistory(selectedAsset.id, chartCurrency), getTransactionsByAsset(selectedAsset.id)])
      .then(([marketResult, transactionResult]) => {
        if (active) {
          setMarketHistory(marketResult)
          setAssetTransactions(transactionResult)
        }
      })
      .catch((requestError: unknown) => { if (active) setMarketError(getImportErrorMessage(requestError)) })
      .finally(() => { if (active) setMarketLoading(false) })
    return () => { active = false }
  }, [selectedAsset?.id, selectedAsset?.marketSymbol, chartCurrency])

  async function saveMarketSymbol() {
    if (!selectedAsset) return
    setSavingSymbol(true)
    setMarketError(null)
    try {
      const updated = await updateAsset(selectedAsset.id, {
        name: selectedAsset.name,
        identifier: selectedAsset.identifier,
        assetType: selectedAsset.assetType,
        platform: selectedAsset.platform,
        currency: selectedAsset.currency,
        marketSymbol: marketSymbol.trim() || null,
      })
      setAssets((current) => current.map((asset) => asset.id === updated.id ? updated : asset))
      setSelectedAsset(updated)
      setMarketSymbol(updated.marketSymbol ?? '')
    } catch (requestError) {
      setMarketError(getImportErrorMessage(requestError))
    } finally {
      setSavingSymbol(false)
    }
  }

  function openAsset(asset: Asset) {
    setSelectedAsset(asset)
    setMarketSymbol(asset.marketSymbol ?? '')
    setChartCurrency(asset.currency === 'USD' ? 'USD' : 'EUR')
    setMarketHistory(null)
    setAssetTransactions([])
    setMarketError(null)
  }

  const platforms = useMemo(() => [...new Set(assets.map((asset) => asset.platform))].sort(), [assets])
  const filteredAssets = useMemo(() => {
    const normalizedSearch = search.trim().toLowerCase()
    return assets
      .filter((asset) => typeFilter === 'ALL' || asset.assetType === typeFilter)
      .filter((asset) => platformFilter === 'ALL' || asset.platform === platformFilter)
      .filter((asset) => !normalizedSearch
        || asset.name.toLowerCase().includes(normalizedSearch)
        || asset.identifier?.toLowerCase().includes(normalizedSearch))
      .sort((left, right) => left.platform.localeCompare(right.platform) || left.name.localeCompare(right.name))
  }, [assets, platformFilter, search, typeFilter])
  const symbolUnchanged = Boolean(selectedAsset && (marketSymbol.trim() || null) === (selectedAsset.marketSymbol ?? null))
  const goldAssetUsesAppleTicker = Boolean(selectedAsset
    && /gold|oro/i.test(selectedAsset.name)
    && marketSymbol.trim().toUpperCase() === 'AAPL')

  return (
    <main className="space-y-6 p-8">
      <div>
        <h2 className="text-xl font-bold text-slate-900">Mis activos</h2>
        <p className="mt-1 text-sm text-slate-500">Selecciona un activo para configurar un símbolo de mercado de referencia y ver sus cotizaciones con tus operaciones.</p>
      </div>

      {error && <ErrorMessage message={error} />}
      {loading && <LoadingMessage />}

      {!loading && !error && assets.length === 0 && (
        <div className="rounded-2xl border border-slate-200 bg-white p-8 text-center">
          <p className="font-semibold text-slate-800">Todavía no tienes activos registrados</p>
          <p className="mt-2 text-sm text-slate-500">Al importar operaciones, los activos vinculados aparecerán aquí.</p>
        </div>
      )}

      {!loading && !error && assets.length > 0 && (
        <section className="overflow-hidden rounded-2xl border border-slate-200 bg-white">
          <div className="grid gap-3 border-b border-slate-100 p-4 md:grid-cols-[minmax(240px,1fr)_190px_190px] md:items-center">
            <label className="relative block">
              <span className="sr-only">Buscar activos</span>
              <Search className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 text-slate-400" size={17} />
              <input
                value={search}
                onChange={(event) => setSearch(event.target.value)}
                placeholder="Buscar por nombre o ISIN"
                className="w-full rounded-lg border border-slate-200 py-2 pl-9 pr-3 text-sm outline-none transition focus:border-emerald-500 focus:ring-2 focus:ring-emerald-100"
              />
            </label>
            <label className="text-sm">
              <span className="sr-only">Filtrar por tipo</span>
              <select value={typeFilter} onChange={(event) => setTypeFilter(event.target.value as Asset['assetType'] | 'ALL')} className="w-full rounded-lg border border-slate-200 bg-white px-3 py-2 text-slate-700">
                <option value="ALL">Todos los tipos</option>
                {Object.entries(assetTypeLabels).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
              </select>
            </label>
            <label className="text-sm">
              <span className="sr-only">Filtrar por plataforma</span>
              <select value={platformFilter} onChange={(event) => setPlatformFilter(event.target.value)} className="w-full rounded-lg border border-slate-200 bg-white px-3 py-2 text-slate-700">
                <option value="ALL">Todas las plataformas</option>
                {platforms.map((platform) => <option key={platform} value={platform}>{platform}</option>)}
              </select>
            </label>
          </div>

          <div className="border-b border-slate-100 px-5 py-3 text-sm text-slate-500">
            Mostrando {filteredAssets.length} de {assets.length} activos
          </div>

          {filteredAssets.length === 0 ? (
            <div className="p-8 text-center text-sm text-slate-500">No hay activos que coincidan con estos filtros.</div>
          ) : (
            <>
              <div className="divide-y divide-slate-100 md:hidden">
                {filteredAssets.map((asset) => (
                  <article key={asset.id} className="p-4">
                    <div className="flex items-start justify-between gap-3">
                      <div className="min-w-0">
                        <button type="button" onClick={() => openAsset(asset)} className="flex items-center gap-2 text-left font-semibold text-slate-900 hover:text-emerald-700 focus-visible:outline-2 focus-visible:outline-emerald-600">
                          <span className="truncate">{asset.name}</span><ChartNoAxesCombined size={15} className="shrink-0 text-emerald-600" />
                        </button>
                        <p className="mt-1 truncate font-mono text-xs text-slate-500">{asset.identifier || 'Sin ISIN o ticker'}</p>
                      </div>
                      <span className="shrink-0 rounded-full bg-slate-100 px-2.5 py-1 text-xs font-medium text-slate-600">{asset.currency}</span>
                    </div>
                    <div className="mt-3 flex flex-wrap gap-2 text-xs">
                      <span className="rounded-full bg-emerald-50 px-2.5 py-1 font-medium text-emerald-700">{assetTypeLabels[asset.assetType]}</span>
                      <span className="rounded-full bg-slate-100 px-2.5 py-1 font-medium text-slate-600">{asset.platform}</span>
                    </div>
                  </article>
                ))}
              </div>
              <div className="hidden overflow-x-auto md:block">
                <table className="w-full min-w-[700px] text-left text-sm">
                  <thead className="bg-slate-50 text-xs uppercase text-slate-500">
                    <tr>
                      <th className="px-5 py-3 font-medium">Activo</th>
                      <th className="px-5 py-3 font-medium">Tipo</th>
                      <th className="px-5 py-3 font-medium">Plataforma</th>
                      <th className="px-5 py-3 font-medium">Identificador</th>
                      <th className="px-5 py-3 font-medium">Divisa</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100">
                    {filteredAssets.map((asset) => (
                      <tr key={asset.id} className="transition hover:bg-slate-50/80">
                        <td className="px-5 py-4">
                          <button type="button" onClick={() => openAsset(asset)} className="flex items-center gap-2 text-left font-semibold text-slate-800 hover:text-emerald-700 focus-visible:outline-2 focus-visible:outline-emerald-600">
                            {asset.name}<ChartNoAxesCombined size={15} className="shrink-0 text-emerald-600" />
                          </button>
                        </td>
                        <td className="px-5 py-4 text-slate-600">{assetTypeLabels[asset.assetType]}</td>
                        <td className="px-5 py-4 text-slate-600">{asset.platform}</td>
                        <td className="px-5 py-4 font-mono text-xs text-slate-500">{asset.identifier || '—'}</td>
                        <td className="px-5 py-4 text-slate-600">{asset.currency}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </>
          )}
        </section>
      )}

      {selectedAsset && (
        <section className="overflow-hidden rounded-2xl border border-slate-200 bg-white">
          <div className="flex flex-wrap items-start justify-between gap-3 border-b border-slate-100 px-5 py-4 sm:px-6">
            <div>
              <h3 className="font-semibold text-slate-900">Mercado de {selectedAsset.name}</h3>
              <p className="mt-1 text-sm text-slate-500">Elige un símbolo de mercado equivalente si el producto exacto no está disponible.</p>
            </div>
            <button type="button" onClick={() => setSelectedAsset(null)} className="rounded-lg border border-slate-200 px-3 py-1.5 text-sm text-slate-600 hover:bg-slate-50">Cerrar</button>
          </div>
          <div className="space-y-4 p-5 sm:p-6">
            <div className="flex flex-col gap-2 sm:flex-row">
              <label className="min-w-0 flex-1">
                <span className="mb-1 block text-xs font-medium text-slate-600">Símbolo de mercado de Twelve Data</span>
                <input value={marketSymbol} onChange={(event) => setMarketSymbol(event.target.value)} placeholder="Ej.: VWCE:XETR o BTC/USD" className="w-full rounded-lg border border-slate-200 px-3 py-2 text-sm outline-none focus:border-emerald-500 focus:ring-2 focus:ring-emerald-100" />
                <span className="mt-1 block text-xs text-slate-500">Referencia guardada para este activo: <strong className="font-semibold text-slate-700">{selectedAsset.marketSymbol || 'ninguna'}</strong></span>
              </label>
              <button type="button" disabled={savingSymbol || symbolUnchanged} onClick={saveMarketSymbol} className="self-end rounded-lg bg-emerald-600 px-4 py-2 text-sm font-semibold text-white hover:bg-emerald-700 disabled:opacity-50">
                {savingSymbol ? 'Guardando…' : symbolUnchanged && selectedAsset.marketSymbol ? 'Guardada' : 'Guardar referencia'}
              </button>
            </div>
            {goldAssetUsesAppleTicker && <p role="alert" className="rounded-lg border border-amber-200 bg-amber-50 p-3 text-sm text-amber-900">AAPL corresponde a Apple, no al oro. Para una referencia de oro puedes usar, por ejemplo, GLD o IAU; comprueba que el símbolo esté disponible en Twelve Data antes de guardarlo.</p>}
            <div className="flex flex-wrap items-center gap-2">
              <span className="mr-1 text-xs font-medium text-slate-600">Ver cotizaciones en</span>
              {(['EUR', 'USD'] as const).map((currency) => (
                <button key={currency} type="button" aria-pressed={chartCurrency === currency} onClick={() => { setMarketHistory(null); setChartCurrency(currency) }} className={`rounded-lg px-3 py-1.5 text-xs font-semibold transition ${chartCurrency === currency ? 'bg-slate-900 text-white' : 'border border-slate-200 bg-white text-slate-600 hover:border-emerald-300 hover:text-emerald-700'}`}>
                  {currency === 'EUR' ? '€ EUR' : '$ USD'}
                </button>
              ))}
            </div>
            {!selectedAsset.marketSymbol && <p className="text-xs text-slate-500">Introduce y guarda un ticker antes de consultar la curva. Puedes elegir un ETF parecido que siga el mismo índice o activo.</p>}
            {marketError && <p role="alert" className="rounded-lg border border-red-200 bg-red-50 p-3 text-sm text-red-800">{marketError}</p>}
            {marketLoading ? <p className="flex items-center gap-2 text-sm text-slate-500"><LoaderCircle className="animate-spin" size={16} /> Cargando precios de mercado…</p> : null}
            {!marketLoading && marketHistory && marketHistory.prices.length === 0 && <p className="text-sm text-slate-500">El proveedor no devolvió precios para este símbolo.</p>}
            {!marketLoading && marketHistory && marketHistory.prices.length > 0 && (
              <Suspense fallback={<p className="text-sm text-slate-500">Preparando gráfico…</p>}>
                <MarketPriceChart key={selectedAsset.id} prices={marketHistory.prices} transactions={assetTransactions} currency={marketHistory.currency} sourceCurrency={marketHistory.sourceCurrency} marketName={marketHistory.marketName} exchange={marketHistory.exchange} latestDate={marketHistory.latestDate} latestClose={marketHistory.latestClose} dailyChange={marketHistory.dailyChange} dailyChangePercent={marketHistory.dailyChangePercent} transactionCurrency={selectedAsset.currency} symbol={marketHistory.marketSymbol} />
              </Suspense>
            )}
          </div>
        </section>
      )}
    </main>
  )
}

function ErrorMessage({ message }: { message: string }) {
  return (
    <div role="alert" className="flex items-start gap-3 rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-800">
      <AlertCircle className="mt-0.5 shrink-0" size={18} />
      <span>{message}</span>
    </div>
  )
}

function LoadingMessage() {
  return (
    <p className="flex items-center gap-2 text-sm text-slate-500">
      <LoaderCircle className="animate-spin" size={16} /> Cargando activos…
    </p>
  )
}
