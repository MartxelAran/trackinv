import PageHeading from '../components/PageHeading'

import { useEffect, useMemo, useState } from 'react'
import { AlertCircle, LoaderCircle, Search } from 'lucide-react'
import { getAssets, getTransactions } from '../services/portfolioService'
import { getImportErrorMessage } from '../services/importService'
import type { Asset, InvestmentTransaction, InvestmentTransactionType } from '../types/portfolio'
import TransactionEditor from '../components/portfolio/TransactionEditor'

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

const PAGE_SIZE = 20

export default function Transactions() {
  const [transactions, setTransactions] = useState<InvestmentTransaction[]>([])
  const [assets, setAssets] = useState<Asset[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)
  const [search, setSearch] = useState('')
  const [typeFilter, setTypeFilter] = useState<InvestmentTransactionType | 'ALL'>('ALL')
  const [platformFilter, setPlatformFilter] = useState('ALL')
  const [amountFilter, setAmountFilter] = useState<'ALL' | 'ESTIMATED' | 'FINAL'>('ALL')
  const [page, setPage] = useState(1)
  const [editing, setEditing] = useState<{ id: number; mode: 'EDIT' | 'DELETE' } | null>(null)
  const [notice, setNotice] = useState<string | null>(null)

  useEffect(() => {
    let active = true
    Promise.all([getTransactions(), getAssets()])
      .then(([transactionResult, assetResult]) => {
        if (active) {
          setTransactions(transactionResult)
          setAssets(assetResult)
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

  const currencyByAsset = new Map(assets.map((asset) => [asset.id, asset.currency]))
  const platformByAsset = useMemo(() => new Map(assets.map((asset) => [asset.id, asset.platform])), [assets])
  const platforms = useMemo(() => [...new Set(assets.map((asset) => asset.platform))].sort(), [assets])
  const filteredTransactions = useMemo(() => {
    const normalizedSearch = search.trim().toLowerCase()
    return transactions.filter((transaction) => {
      const platform = platformByAsset.get(transaction.assetId) ?? ''
      const matchesSearch = !normalizedSearch
        || transaction.assetName.toLowerCase().includes(normalizedSearch)
        || platform.toLowerCase().includes(normalizedSearch)
        || transaction.date.includes(normalizedSearch)
      const matchesType = typeFilter === 'ALL' || transaction.type === typeFilter
      const matchesPlatform = platformFilter === 'ALL' || platform === platformFilter
      const matchesAmount = amountFilter === 'ALL'
        || (amountFilter === 'ESTIMATED' ? transaction.totalAmountEstimated : !transaction.totalAmountEstimated)
      return matchesSearch && matchesType && matchesPlatform && matchesAmount
    }).sort((a, b) => `${b.date}T${b.time}`.localeCompare(`${a.date}T${a.time}`) || b.id - a.id)
  }, [amountFilter, platformByAsset, platformFilter, search, transactions, typeFilter])
  const pageCount = Math.max(1, Math.ceil(filteredTransactions.length / PAGE_SIZE))
  const visibleTransactions = filteredTransactions.slice((page - 1) * PAGE_SIZE, page * PAGE_SIZE)
  function actions(id: number) {
    return <div className="flex gap-2"><button onClick={() => setEditing({ id, mode: 'EDIT' })} aria-label={`Editar operación ${id}`} className="rounded-lg border border-slate-200 px-2.5 py-1.5 text-xs text-slate-600 hover:bg-slate-50">Editar</button><button onClick={() => setEditing({ id, mode: 'DELETE' })} aria-label={`Eliminar operación ${id}`} className="rounded-lg border border-red-100 px-2.5 py-1.5 text-xs text-red-700 hover:bg-red-50">Eliminar</button></div>
  }

  return (
    <main className="page-shell">
      <PageHeading eyebrow="ACTIVIDAD" title="Historial de operaciones" description="Revisa cada movimiento y mantén tu historial al día." />

      {notice && <p role="status" className="rounded-lg bg-emerald-50 p-3 text-sm text-emerald-800">{notice}</p>}
      {error && (
        <div role="alert" className="flex items-start gap-3 rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-800">
          <AlertCircle className="mt-0.5 shrink-0" size={18} />
          <span>{error}</span>
        </div>
      )}
      {loading && <p className="flex items-center gap-2 text-sm text-slate-500"><LoaderCircle className="animate-spin" size={16} /> Cargando operaciones…</p>}

      {!loading && !error && transactions.length === 0 && (
        <div className="surface p-8 text-center">
          <p className="font-semibold text-slate-800">No hay operaciones registradas</p>
          <p className="mt-2 text-sm text-slate-500">Cuando importes o registres operaciones, aparecerán aquí.</p>
        </div>
      )}

      {!loading && !error && transactions.length > 0 && (
        <>
          <section className="grid gap-3 sm:grid-cols-3">
            <CountCard label="Operaciones" value={transactions.length} />
            <CountCard label="Coinciden con filtros" value={filteredTransactions.length} />
            <CountCard label="Importes estimados" value={transactions.filter((transaction) => transaction.totalAmountEstimated).length} />
          </section>

          <section className="overflow-hidden surface">
            <div className="grid gap-3 border-b border-slate-100 p-4 sm:grid-cols-2 xl:grid-cols-4">
              <label className="relative block sm:col-span-2 xl:col-span-1">
                <span className="sr-only">Buscar operaciones</span>
                <Search className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 text-slate-400" size={17} />
                <input
                  value={search}
                  onChange={(event) => { setSearch(event.target.value); setPage(1) }}
                  placeholder="Buscar activo o fecha"
                  className="w-full rounded-lg border border-slate-200 py-2 pl-9 pr-3 text-sm outline-none transition focus:border-emerald-500 focus:ring-2 focus:ring-emerald-100"
                />
              </label>
              <label>
                <span className="sr-only">Filtrar por operación</span>
                <select value={typeFilter} onChange={(event) => { setTypeFilter(event.target.value as InvestmentTransactionType | 'ALL'); setPage(1) }} className="w-full rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm text-slate-700">
                  <option value="ALL">Todos los tipos</option>
                  {Object.entries(typeLabels).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
                </select>
              </label>
              <label>
                <span className="sr-only">Filtrar por plataforma</span>
                <select value={platformFilter} onChange={(event) => { setPlatformFilter(event.target.value); setPage(1) }} className="w-full rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm text-slate-700">
                  <option value="ALL">Todas las plataformas</option>
                  {platforms.map((platform) => <option key={platform} value={platform}>{platform}</option>)}
                </select>
              </label>
              <label>
                <span className="sr-only">Filtrar por fiabilidad del importe</span>
                <select value={amountFilter} onChange={(event) => { setAmountFilter(event.target.value as 'ALL' | 'ESTIMATED' | 'FINAL'); setPage(1) }} className="w-full rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm text-slate-700">
                  <option value="ALL">Importes: todos</option>
                  <option value="FINAL">Importe informado</option>
                  <option value="ESTIMATED">Importe estimado</option>
                </select>
              </label>
            </div>

            {filteredTransactions.length === 0 ? (
              <div className="p-10 text-center">
                <p className="font-medium text-slate-800">No hay operaciones que coincidan</p>
                <p className="mt-1 text-sm text-slate-500">Prueba a cambiar la búsqueda o los filtros.</p>
              </div>
            ) : (
              <>
                <div className="divide-y divide-slate-100 md:hidden">
                  {visibleTransactions.map((transaction) => {
                    const currency = currencyByAsset.get(transaction.assetId) ?? 'EUR'
                    const platform = platformByAsset.get(transaction.assetId) ?? '—'
                    return (
                      <article key={transaction.id} className="space-y-3 p-4">
                        <div className="flex items-start justify-between gap-3">
                          <div className="min-w-0">
                            <p className="truncate font-semibold text-slate-900">{transaction.assetName}</p>
                            <p className="mt-1 text-xs text-slate-500">{platform}</p>
                          </div>
                          <div className="text-right">
                            <p className="font-semibold tabular-nums text-slate-900">{formatMoney(transaction.totalAmount, currency)}</p>
                            {transaction.totalAmountEstimated && <p className="mt-1 text-xs text-amber-700">Importe estimado</p>}
                          </div>
                        </div>
                        <div className="flex flex-wrap items-center gap-2 text-xs">
                          <span className={`rounded-full px-2.5 py-1 font-medium ${typeColors[transaction.type]}`}>{typeLabels[transaction.type]}</span>
                          <span className="text-slate-500">{formatDate(transaction.date)} · {transaction.time?.slice(0, 5) ?? '00:00'}</span>
                          {transaction.dateIsOrderDate && <span className="text-amber-700">Fecha de orden</span>}
                        </div>
                        <div className="grid grid-cols-2 gap-2 border-t border-slate-100 pt-3 text-xs">
                          <Detail label="Unidades" value={formatQuantity(transaction.quantity)} />
                          <Detail label="Precio unitario" value={formatMoney(transaction.unitPrice, currency)} />
                          <Detail label="Comisión" value={formatMoney(transaction.fees, currency)} />
                          <Detail label="Impuestos" value={formatMoney(transaction.taxes, currency)} />
                        </div>
                        {actions(transaction.id)}
                      </article>
                    )
                  })}
                </div>

                <div className="hidden overflow-x-auto md:block">
                  <table className="w-full min-w-[1080px] text-left text-sm">
                    <thead className="bg-slate-50 text-xs uppercase text-slate-500">
                      <tr>
                        <th className="px-4 py-3 font-medium">Fecha</th>
                        <th className="px-4 py-3 font-medium">Activo / plataforma</th>
                        <th className="px-4 py-3 font-medium">Operación</th>
                        <th className="px-4 py-3 text-right font-medium">Unidades</th>
                        <th className="px-4 py-3 text-right font-medium">Precio unitario</th>
                        <th className="px-4 py-3 text-right font-medium">Comisión</th>
                        <th className="px-4 py-3 text-right font-medium">Impuestos</th>
                        <th className="px-4 py-3 text-right font-medium">Importe</th>
                        <th className="px-4 py-3 font-medium">Acciones</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-slate-100">
                      {visibleTransactions.map((transaction) => {
                        const currency = currencyByAsset.get(transaction.assetId) ?? 'EUR'
                        return (
                          <tr key={transaction.id} className="transition hover:bg-slate-50/80">
                            <td className="whitespace-nowrap px-4 py-4 text-slate-600">
                              <div>{formatDate(transaction.date)}</div>
                              <div className="mt-1 flex items-center gap-2 text-xs text-slate-400">
                                <span>{transaction.time?.slice(0, 5) ?? '00:00'}</span>
                                {transaction.dateIsOrderDate && <span className="rounded bg-amber-50 px-1.5 py-0.5 text-amber-700">Fecha de orden</span>}
                              </div>
                            </td>
                            <td className="px-4 py-4">
                              <p className="font-medium text-slate-800">{transaction.assetName}</p>
                              <p className="mt-1 text-xs text-slate-500">{platformByAsset.get(transaction.assetId) ?? '—'}</p>
                            </td>
                            <td className="px-4 py-4"><span className={`rounded-full px-2.5 py-1 text-xs font-medium ${typeColors[transaction.type]}`}>{typeLabels[transaction.type]}</span></td>
                            <td className="px-4 py-4 text-right tabular-nums text-slate-700">{formatQuantity(transaction.quantity)}</td>
                            <td className="px-4 py-4 text-right tabular-nums text-slate-700">{formatMoney(transaction.unitPrice, currency)}</td>
                            <td className="px-4 py-4 text-right tabular-nums text-slate-700">{formatMoney(transaction.fees, currency)}</td>
                            <td className="px-4 py-4 text-right tabular-nums text-slate-700">{formatMoney(transaction.taxes, currency)}</td>
                            <td className="px-4 py-4 text-right font-semibold tabular-nums text-slate-800">
                              <div>{formatMoney(transaction.totalAmount, currency)}</div>
                              {transaction.totalAmountEstimated && <div className="mt-1 text-xs font-normal text-amber-700">Estimado</div>}
                            </td>
                            <td className="px-4 py-4">{actions(transaction.id)}</td>
                          </tr>
                        )
                      })}
                    </tbody>
                  </table>
                </div>

                <div className="flex flex-wrap items-center justify-between gap-3 border-t border-slate-100 px-4 py-3">
                  <p className="text-sm text-slate-500">Página {page} de {pageCount}</p>
                  <div className="flex gap-2">
                    <button type="button" disabled={page <= 1} onClick={() => setPage((current) => Math.max(1, current - 1))} className="rounded-lg border border-slate-200 px-3 py-2 text-sm font-medium text-slate-700 disabled:cursor-not-allowed disabled:opacity-40">Anterior</button>
                    <button type="button" disabled={page >= pageCount} onClick={() => setPage((current) => Math.min(pageCount, current + 1))} className="rounded-lg border border-slate-200 px-3 py-2 text-sm font-medium text-slate-700 disabled:cursor-not-allowed disabled:opacity-40">Siguiente</button>
                  </div>
                </div>
              </>
            )}
          </section>
        </>
      )}
      {editing && <TransactionEditor key={`${editing.id}:${editing.mode}`} {...editing} assets={assets}
        onClose={() => setEditing(null)}
        onSaved={updated => { setTransactions(current => current.map(row => row.id === updated.id ? updated : row)); setPage(1); setEditing(null); setNotice('Operación actualizada. Las posiciones se recalculan a partir del historial.') }}
        onDeleted={id => { setTransactions(current => current.filter(row => row.id !== id)); setPage(1); setEditing(null); setNotice('Operación eliminada. Las posiciones se recalculan a partir del historial.') }} />}
    </main>
  )
}

function formatDate(value: string) {
  const [year, month, day] = value.split('-')
  return `${day}/${month}/${year}`
}

function formatQuantity(value: number | null) {
  if (value === null) return '—'
  return new Intl.NumberFormat('es-ES', { maximumFractionDigits: 8 }).format(value)
}

function formatMoney(value: number | null, currency: string) {
  if (value === null) return '—'
  return new Intl.NumberFormat('es-ES', { style: 'currency', currency }).format(value)
}

function CountCard({ label, value }: { label: string; value: number }) {
  return (
    <div className="rounded-xl border border-slate-200 bg-white p-4">
      <p className="text-sm text-slate-500">{label}</p>
      <p className="mt-1 text-2xl font-bold tabular-nums text-slate-900">{value}</p>
    </div>
  )
}

function Detail({ label, value }: { label: string; value: string }) {
  return (
    <div>
      <p className="text-slate-400">{label}</p>
      <p className="mt-0.5 font-medium tabular-nums text-slate-700">{value}</p>
    </div>
  )
}
