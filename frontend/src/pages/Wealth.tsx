import { useEffect, useState } from 'react'
import { ChevronDown, Landmark } from 'lucide-react'
import { Link } from 'react-router-dom'
import WealthChart from '../components/wealth/WealthChart'
import { getWealth } from '../services/wealthService'
import { getImportErrorMessage } from '../services/importService'
import type { CurrencyWealth, WealthOverview } from '../types/wealth'
import { wealthDate, wealthMoney } from '../utils/wealthFormat'
import '../components/wealth/wealth.css'

export default function Wealth() {
  const [overview, setOverview] = useState<WealthOverview>()
  const [error, setError] = useState('')
  const [revision, setRevision] = useState(0)
  const [currency, setCurrency] = useState('EUR')

  useEffect(() => {
    const request = new AbortController()
    getWealth(request.signal).then(result => {
      if (!request.signal.aborted) setOverview(result)
    }).catch(failure => {
      if (!request.signal.aborted) setError(getImportErrorMessage(failure))
    })
    return () => request.abort()
  }, [revision])

  const selected = overview?.currencies.find(row => row.currency === currency) ?? overview?.currencies[0]

  return <main className="page-shell wealth-page">
    <div className="flex flex-wrap items-end justify-between gap-4">
      <div>
        <h1 className="text-2xl font-semibold tracking-tight text-slate-900 sm:text-3xl">Patrimonio financiero</h1>
        <p className="mt-2 text-sm text-slate-500">Tus cuentas y el valor estimado de todas tus carteras.</p>
      </div>
      <Link to="/wealth/accounts" className="secondary-action">Gestionar cuentas</Link>
    </div>

    {error ? <div className="surface space-y-3 p-4">
      <p role="alert" className="text-sm text-red-800">{error}</p>
      <button className="secondary-action" onClick={() => { setError(''); setRevision(current => current + 1) }}>Volver a intentar</button>
    </div> : !overview ? <p role="status" className="text-sm text-slate-500">Calculando patrimonio…</p>
      : !selected ? <section className="surface grid justify-items-center gap-3 p-8 text-center">
        <Landmark size={26} className="text-emerald-700" aria-hidden="true" />
        <h2 className="font-semibold text-slate-900">Empieza con un saldo</h2>
        <p className="max-w-sm text-sm text-slate-500">Añade una cuenta bancaria o registra una inversión para empezar a ver tu patrimonio.</p>
        <Link to="/wealth/accounts" className="primary-action">Ir a cuentas</Link>
      </section> : <>
        <WealthSummary key={selected.currency} data={selected} currencies={overview.currencies.map(row => row.currency)} onCurrency={setCurrency} />
        <WealthChart key={selected.currency} data={selected} />
        {overview.warnings.length > 0 && <details className="surface p-4">
          <summary className="cursor-pointer text-sm font-medium text-slate-700">Cómo se valoran las inversiones</summary>
          <ul className="mt-3 list-disc space-y-2 pl-5 text-xs leading-5 text-slate-600">{overview.warnings.map(warning => <li key={warning}>{warning}</li>)}</ul>
          <Link className="mt-3 inline-block text-sm font-medium text-emerald-700" to="/market-status">Revisar cotizaciones</Link>
        </details>}
      </>}
  </main>
}

function WealthSummary({ data, currencies, onCurrency }: { data: CurrencyWealth; currencies: string[]; onCurrency: (value: string) => void }) {
  const [expanded, setExpanded] = useState<'cash' | 'investments' | null>(null)
  const { currency } = data
  const latest = data.history.at(-1)
  const partial = data.unvaluedPositions > 0
  const money = (value: number) => wealthMoney(value, currency)

  return <section aria-label="Patrimonio registrado" className="surface overflow-hidden">
    <div className="wealth-hero p-5 sm:p-7">
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div className="min-w-0">
          <h2 className="wealth-hero-muted text-sm font-medium">{partial ? 'Patrimonio parcial' : 'Patrimonio registrado'}</h2>
          <p className="mt-2 break-words text-4xl font-semibold tracking-tight tabular-nums sm:text-5xl">
            {partial && data.knownTotal === 0 && !data.institutions.length ? 'Pendiente de valoración' : money(data.knownTotal)}
          </p>
        </div>
        {currencies.length > 1 && <label className="wealth-hero-muted grid gap-1 text-xs">Divisa
          <select className="wealth-field rounded-lg border bg-white px-2 py-2 text-sm font-medium text-slate-900" value={currency}
            onChange={event => onCurrency(event.target.value)}>{currencies.map(code => <option key={code}>{code}</option>)}</select>
        </label>}
      </div>
      <p className="wealth-hero-muted mt-3 text-xs leading-5">
        {latest && <>A {wealthDate(latest.date)}</>}
        {latest?.oldestBalanceDate && <> · Saldo más antiguo del cálculo: {wealthDate(latest.oldestBalanceDate)}</>}
        {currencies.length > 1 && <> · Importes por divisa</>}
      </p>
      {partial && <p className="wealth-hero-warning mt-2 text-sm">
        {data.unvaluedPositions === 1 ? 'Falta valorar 1 posición' : `Faltan por valorar ${data.unvaluedPositions} posiciones`}.
        {' '}La cifra recoge los saldos y las posiciones con datos disponibles.
      </p>}
    </div>

    <div className="space-y-4 p-4 sm:p-5">
      {data.knownTotal > 0 && <div className="flex h-3 overflow-hidden rounded-full bg-slate-100"
        aria-label="Distribución entre cuentas e inversiones">
        <div className="wealth-segment wealth-cash" style={{ width: `${data.cashPercent}%` }} />
        <div className="wealth-segment wealth-investments flex-1" />
      </div>}
      <div className="grid gap-2 sm:grid-cols-2">
        <button type="button" className="wealth-breakdown wealth-cash rounded-xl px-3 py-3 text-left"
          aria-expanded={expanded === 'cash'} aria-controls="wealth-cash" onClick={() => setExpanded(current => current === 'cash' ? null : 'cash')}>
          <span className="flex items-center justify-between gap-2 text-xs font-semibold">Cuentas y efectivo <ChevronDown size={16} aria-hidden="true" /></span>
          <span className="mt-1 block break-words text-base font-semibold tabular-nums text-slate-900">{data.institutions.length ? money(data.cash) : 'Sin cuentas'}</span>
        </button>
        <button type="button" className="wealth-breakdown wealth-investments rounded-xl px-3 py-3 text-left"
          aria-expanded={expanded === 'investments'} aria-controls="wealth-investments"
          onClick={() => setExpanded(current => current === 'investments' ? null : 'investments')}>
          <span className="flex items-center justify-between gap-2 text-xs font-semibold">Inversiones estimadas <ChevronDown size={16} aria-hidden="true" /></span>
          <span className="mt-1 block break-words text-base font-semibold tabular-nums text-slate-900">{data.portfolios.length
            ? partial && data.investments === 0 ? 'Pendiente de valoración' : money(data.investments)
            : 'Sin inversiones'}</span>
        </button>
      </div>
      <div id="wealth-cash" hidden={expanded !== 'cash'}>
        {data.institutions.length ? <ul className="divide-y divide-slate-100">{data.institutions.map(row =>
          <li key={`${row.kind}:${row.name}`} className="flex flex-wrap justify-between gap-2 py-2 text-sm text-slate-700">
            <span className="min-w-0 break-words">{row.name}{row.kind === 'BROKER' && <span className="ml-2 text-xs text-slate-500">Efectivo en bróker</span>}</span>
            <span className="font-medium tabular-nums">{money(row.amount)}</span>
          </li>)}</ul> : <Link className="text-sm font-medium text-emerald-700" to="/wealth/accounts">Añadir una cuenta en {currency}</Link>}
      </div>
      <div id="wealth-investments" hidden={expanded !== 'investments'}>
        {data.portfolios.length ? <ul className="divide-y divide-slate-100">{data.portfolios.map(row =>
          <li key={row.id} className="flex flex-wrap justify-between gap-2 py-2 text-sm text-slate-700">
            <span className="min-w-0 break-words">{row.name}{row.unvaluedPositions > 0 && <span className="ml-2 text-xs text-amber-800">Valoración parcial</span>}</span>
            <span className="font-medium tabular-nums">{row.unvaluedPositions && row.amount === 0 ? 'Pendiente de valoración' : money(row.amount)}</span>
          </li>)}</ul> : <p className="text-sm text-slate-500">Aún no hay inversiones en {currency}.</p>}
      </div>
    </div>
  </section>
}
