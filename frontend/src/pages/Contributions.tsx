import { useLocation, useSearchParams } from 'react-router-dom'
import CalendarField from '../components/CalendarField'
import PageHeading from '../components/PageHeading'
import { useEffect, useState } from 'react'
import { LoaderCircle, Plus } from 'lucide-react'
import { getContributions, createContribution } from '../services/contributionService'
import { getAssets, getTransactions } from '../services/portfolioService'
import { getImportErrorMessage } from '../services/importService'
import type { ContributionCalendar, ContributionInput } from '../types/contributions'
import type { Asset, InvestmentTransaction } from '../types/portfolio'
import ContributionForm from '../components/portfolio/ContributionForm'
import ContributionCard from '../components/portfolio/ContributionCard'
import { localToday } from '../utils/dates'
import { money } from '../utils/planningFormat'

export default function Contributions() {
  const { key } = useLocation()
  const [params, setParams] = useSearchParams()
  const requested = params.get('month') ?? ''
  const month = /^\d{4}-(0[1-9]|1[0-2])$/.test(requested) ? requested : localToday().slice(0, 7)
  const [data, setData] = useState<ContributionCalendar | null>(null)
  const [assets, setAssets] = useState<Asset[]>([])
  const [transactions, setTransactions] = useState<InvestmentTransaction[]>([])
  const [revision, setRevision] = useState(0)
  const [loading, setLoading] = useState(true)
  const [creating, setCreating] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [notice, setNotice] = useState<string | null>(null)
  useEffect(() => {
    const request = new AbortController()
    Promise.all([getContributions(month, request.signal), getAssets(), getTransactions()]).then(([calendar, assetRows, transactionRows]) => {
      if (!request.signal.aborted) { setData(calendar); setAssets(assetRows); setTransactions(transactionRows) }
    }).catch(failure => { if (!request.signal.aborted) setError(getImportErrorMessage(failure)) })
      .finally(() => { if (!request.signal.aborted) setLoading(false) })
    return () => request.abort()
  }, [month, revision, key])
  function reload() { window.dispatchEvent(new Event('contributions-changed')); setError(null); setLoading(true); setRevision(current => current + 1) }
  async function create(input: ContributionInput) { await createContribution(input); setCreating(false); setParams({ month: input.startDate.slice(0, 7) }); setNotice('Plan mensual guardado. Confirma la compra cuando se ejecute.'); reload() }
  return <main className="page-shell">
    <PageHeading eyebrow="PASO A PASO" title="Tus aportaciones mensuales" description="Planifica tus compras y haz del ahorro un hábito."><button disabled={creating || loading} onClick={() => setCreating(true)} className="primary-action"><Plus size={16} />Nuevo plan</button></PageHeading>
    <div className="flex flex-wrap items-end gap-3"><CalendarField label="Mes de las aportaciones" labelClassName="text-xs font-medium text-slate-600" type="month" required value={month} onChange={value => { if (value && value !== month) { setLoading(true); setError(null); setNotice(null); setParams({ month: value }) } }} className="mt-1 block rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm" /><button disabled={loading} onClick={reload} className="rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm text-slate-600 disabled:opacity-40">Actualizar calendario</button></div>
    {notice && <p role="status" className="rounded-lg bg-emerald-50 p-3 text-sm text-emerald-800">{notice}</p>}
    {error && <p role="alert" className="rounded-lg bg-red-50 p-3 text-sm text-red-800">{error}<button onClick={reload} className="ml-2 underline">Reintentar</button></p>}
    {creating && <ContributionForm assets={assets} onCancel={() => setCreating(false)} onSave={create} />}
    {loading ? <p className="flex items-center gap-2 text-sm text-slate-500"><LoaderCircle size={16} className="animate-spin" />Cargando calendario…</p> : data?.month === month && <>
      <div className="grid gap-3 lg:grid-cols-2">{data.totals.map(total => <dl key={total.currency} className="grid grid-cols-3 gap-3 rounded-xl border border-slate-200 bg-white p-4"><div><dt className="text-xs text-slate-500">Previsto · {total.currency}</dt><dd className="mt-1 font-semibold">{money(total.planned, total.currency)}</dd></div><div><dt className="text-xs text-slate-500">Compras vinculadas</dt><dd className="mt-1 font-semibold text-emerald-700">{money(total.completed, total.currency)}</dd></div><div><dt className="text-xs text-slate-500">Pendiente</dt><dd className="mt-1 font-semibold">{money(total.pending, total.currency)}</dd></div></dl>)}</div>
      {data.plans.length ? data.plans.slice().sort((a, b) => Number(b.ready) - Number(a.ready)).map(plan => <ContributionCard key={`${plan.id}:${month}:${revision}`} plan={plan} month={month}
        assets={assets.filter(asset => asset.currency === plan.currency && (!plan.assetId || asset.id === plan.assetId))}
        onChanged={message => { setNotice(message ?? null); reload() }} purchases={transactions.filter(row => row.type === 'BUY' && (!plan.assetId || row.assetId === plan.assetId) && row.date.startsWith(month) && row.date <= localToday() && !row.totalAmountEstimated && !row.dateIsOrderDate && assets.find(asset => asset.id === row.assetId)?.currency === plan.currency && !data.plans.some(item => item.transactionId === row.id))} />) : <div className="rounded-2xl border border-dashed border-slate-300 bg-white p-8 text-center"><p className="font-medium text-slate-800">Crea tu primer plan mensual</p><p className="mt-2 text-sm text-slate-500">Por ejemplo, 200 € al mes para tu cartera a largo plazo.</p></div>}
    </>}
    <p className="text-xs leading-5 text-slate-500">Los planes son mensuales y se guardan por cartera. Puedes pausarlos conservando las compras vinculadas; para cambiar el importe o el día, pausa el plan anterior y crea otro con la nueva fecha de inicio. Los avisos aparecen en Trackinv desde el día previsto. Trackinv no envía órdenes al bróker.</p>
  </main>
}
