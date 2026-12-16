import PageHeading from '../components/PageHeading'
import AssetAvatar from '../components/AssetAvatar'

import { useEffect, useLayoutEffect, useMemo, useRef, useState } from 'react'
import type { MouseEvent } from 'react'
import { AlertCircle, ArrowLeft, ChartNoAxesCombined, LoaderCircle, Search } from 'lucide-react'
import { Link, Navigate, useLocation, useNavigate, useParams, useSearchParams } from 'react-router-dom'
import { getAssets } from '../services/portfolioService'
import { getImportErrorMessage } from '../services/importService'
import type { Asset } from '../types/portfolio'
import AssetMarketPanel from '../components/portfolio/AssetMarketPanel'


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
  const [searchParams] = useSearchParams()
  const { assetId } = useParams()
  const location = useLocation()
  const navigate = useNavigate()
  const listPosition = useRef<{ left: number; top: number; link: HTMLAnchorElement } | null>(null)
  const detail = useRef<HTMLElement>(null)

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

  const selectedAsset = assets.find((asset) => String(asset.id) === assetId)
  const legacyAssetId = !assetId && searchParams.get('assetId')

  useLayoutEffect(() => {
    if (assetId) {
      detail.current?.focus({ preventScroll: true })
      window.scrollTo({ top: 0, left: 0, behavior: 'instant' })
    } else if (listPosition.current) {
      const { left, top, link } = listPosition.current
      link.focus({ preventScroll: true })
      window.scrollTo({ left, top, behavior: 'instant' })
    }
  }, [assetId])

  function rememberListPosition(event: MouseEvent<HTMLAnchorElement>) {
    if (event.button !== 0 || event.metaKey || event.altKey || event.ctrlKey || event.shiftKey) return
    listPosition.current = { left: window.scrollX, top: window.scrollY, link: event.currentTarget }
  }

  function returnToAssets() {
    if (location.state?.fromAssetList && listPosition.current) {
      void navigate(-1)
    } else {
      void navigate('/portfolio', { replace: true })
    }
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
  if (legacyAssetId && /^\d+$/.test(legacyAssetId)) return <Navigate to={`/portfolio/${legacyAssetId}`} replace />

  return (
    <>
    <main className="page-shell" hidden={Boolean(assetId)}>
      <PageHeading eyebrow="MI PATRIMONIO" title="Mis activos" description="Todos tus instrumentos y plataformas, con sus referencias de mercado en un mismo lugar." />

      {error && <ErrorMessage message={error} />}
      {loading && <LoadingMessage />}

      {!loading && !error && assets.length === 0 && (
        <div className="surface p-8 text-center">
          <p className="font-semibold text-slate-800">Todavía no tienes activos registrados</p>
          <p className="mt-2 text-sm text-slate-500">Al importar operaciones, los activos vinculados aparecerán aquí.</p>
        </div>
      )}

      {!loading && !error && assets.length > 0 && (
        <section className="overflow-hidden surface">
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
                      <div className="flex min-w-0 items-center gap-3">
                        <AssetAvatar name={asset.name} />
                        <div className="min-w-0">
                        <Link to={`/portfolio/${asset.id}`} state={{ fromAssetList: true }} onClick={rememberListPosition} className="flex items-center gap-2 text-left font-semibold text-slate-900 hover:text-emerald-700 focus-visible:outline-2 focus-visible:outline-emerald-600">
                          <span className="truncate">{asset.name}</span>
                        </Link>
                        <p className="mt-1 truncate font-mono text-xs text-slate-500">{asset.identifier || 'Sin ISIN o ticker'}</p>
                        </div>
                      </div>
                      <span className="shrink-0 rounded-full bg-slate-100 px-2.5 py-1 text-xs font-medium text-slate-600">{asset.currency}</span>
                    </div>
                    <div className="mt-2 flex flex-wrap items-center justify-between gap-x-3 gap-y-1">
                      <div className="flex min-w-0 flex-wrap gap-2 text-xs">
                        <span className="rounded-full bg-emerald-50 px-2.5 py-1 font-medium text-emerald-700">{assetTypeLabels[asset.assetType]}</span>
                        <span className="rounded-full bg-slate-100 px-2.5 py-1 font-medium text-slate-600">{asset.platform}</span>
                      </div>
                      <AssetCurveLink asset={asset} onClick={rememberListPosition} />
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
                      <th className="px-5 py-3 text-right font-medium">Cotización</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100">
                    {filteredAssets.map((asset) => (
                      <tr key={asset.id} className="transition hover:bg-slate-50/80">
                        <td className="px-5 py-4">
                          <div className="flex items-center gap-3"><AssetAvatar name={asset.name} />
                          <Link to={`/portfolio/${asset.id}`} state={{ fromAssetList: true }} onClick={rememberListPosition} className="flex items-center gap-2 text-left font-semibold text-slate-800 hover:text-emerald-700 focus-visible:outline-2 focus-visible:outline-emerald-600">
                            {asset.name}
                          </Link>
                          </div>
                        </td>
                        <td className="px-5 py-4 text-slate-600">{assetTypeLabels[asset.assetType]}</td>
                        <td className="px-5 py-4 text-slate-600">{asset.platform}</td>
                        <td className="px-5 py-4 font-mono text-xs text-slate-500">{asset.identifier || '—'}</td>
                        <td className="px-5 py-4 text-slate-600">{asset.currency}</td>
                        <td className="whitespace-nowrap px-5 py-3 text-right"><AssetCurveLink asset={asset} onClick={rememberListPosition} /></td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </>
          )}
        </section>
      )}

    </main>
    {assetId && (
      <main ref={detail} tabIndex={-1} className="page-shell space-y-4 focus:outline-none sm:space-y-5">
        <header className="space-y-1">
          <button type="button" className="inline-flex min-h-10 items-center gap-2 rounded-lg text-sm font-medium text-slate-600 hover:text-emerald-700" onClick={returnToAssets}>
            <ArrowLeft size={17} aria-hidden="true" /> Volver a activos
          </button>
          {selectedAsset && <div>
            <h1 className="break-words text-2xl font-semibold leading-tight tracking-tight text-slate-900 sm:text-[30px]">{selectedAsset.name}</h1>
            <p className="mt-1 break-words text-sm text-slate-500">{[selectedAsset.platform, assetTypeLabels[selectedAsset.assetType], selectedAsset.identifier, selectedAsset.currency].filter(Boolean).join(' · ')}</p>
          </div>}
        </header>
        {loading && <LoadingMessage />}
        {error && <ErrorMessage message={error} />}
        {!loading && !error && !selectedAsset && <PageHeading eyebrow="CARTERA" title="Activo no disponible" description="No encontramos este activo en la cartera activa." />}
        {selectedAsset && (
          <AssetMarketPanel key={selectedAsset.id} asset={selectedAsset}
            initiallyConfigure={Boolean(location.state?.configureReference && !selectedAsset.marketSymbol)}
            onUpdated={updated => setAssets(current => current.map(asset => asset.id === updated.id ? updated : asset))} />
        )}
      </main>
    )}
    </>
  )
}

function AssetCurveLink({ asset, onClick }: { asset: Asset; onClick: (event: MouseEvent<HTMLAnchorElement>) => void }) {
  const label = asset.marketSymbol ? 'Ver curva' : 'Configurar cotización'
  return (
    <Link to={`/portfolio/${asset.id}`} state={{ fromAssetList: true, configureReference: !asset.marketSymbol }} onClick={onClick}
      aria-label={`${label} de ${asset.name}`}
      className="inline-flex min-h-11 items-center gap-1.5 rounded-lg px-2 text-xs font-semibold text-emerald-700 hover:bg-emerald-50">
      <ChartNoAxesCombined size={16} aria-hidden="true" /> {label}
    </Link>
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
