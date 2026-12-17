import { useEffect, useState } from 'react'
import { Landmark, Plus, Wallet } from 'lucide-react'
import { BalanceBatchForm, NewAccountForm } from '../components/wealth/CashAccountForms'
import { getCashAccounts } from '../services/wealthService'
import { getImportErrorMessage } from '../services/importService'
import { wealthDate, wealthMoney } from '../utils/wealthFormat'
import type { CashAccount } from '../types/wealth'

export default function CashAccounts() {
  const [accounts, setAccounts] = useState<CashAccount[]>([])
  const [mode, setMode] = useState<'new' | 'batch' | null>(null)
  const [revision, setRevision] = useState(0)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')

  useEffect(() => {
    const request = new AbortController()
    getCashAccounts(request.signal).then(result => {
      if (request.signal.aborted) return
      setAccounts(result)
      setLoading(false)
    }).catch(failure => {
      if (request.signal.aborted) return
      setError(getImportErrorMessage(failure))
      setLoading(false)
    })
    return () => request.abort()
  }, [revision])

  function reload() {
    setError('')
    setLoading(true)
    setRevision(current => current + 1)
  }

  function saved(message: string) {
    setMode(null)
    setNotice(message)
    reload()
  }

  function open(next: 'new' | 'batch') {
    setNotice('')
    setMode(next)
  }

  const groups = new Map<string, CashAccount[]>()
  for (const account of accounts) {
    const key = `${account.kind}:${account.institution}`
    const group = groups.get(key)
    if (group) group.push(account)
    else groups.set(key, [account])
  }

  return <main className="page-shell">
    <div className="flex flex-wrap items-end justify-between gap-4">
      <div>
        <h1 className="text-2xl font-semibold tracking-tight text-slate-900 sm:text-3xl">Cuentas</h1>
        <p className="mt-2 text-sm text-slate-500">Saldos de tus bancos y efectivo disponible en brókeres.</p>
      </div>
      {!loading && !error && !mode && accounts.length > 0 && <div className="flex flex-wrap gap-2">
        <button className="secondary-action" onClick={() => open('new')}><Plus size={16} aria-hidden="true" /> Añadir cuenta</button>
        <button className="primary-action" onClick={() => open('batch')}>Actualizar saldos</button>
      </div>}
    </div>

    {notice && <p role="status" className="rounded-xl bg-emerald-50 p-3 text-sm text-emerald-800">{notice}</p>}
    {loading && <p role="status" className="text-sm text-slate-500">Cargando cuentas…</p>}
    {error && <div className="surface space-y-3 p-4">
      <p role="alert" className="text-sm text-red-800">{error}</p>
      <button className="secondary-action" onClick={reload}>Volver a intentar</button>
    </div>}
    {mode === 'new' && <NewAccountForm onCancel={() => setMode(null)} onSaved={saved} />}
    {mode === 'batch' && <BalanceBatchForm accounts={accounts} onCancel={() => setMode(null)} onSaved={saved} />}
    {!loading && !error && !mode && !accounts.length && <section className="surface grid justify-items-center gap-3 p-8 text-center">
      <Landmark size={26} className="text-emerald-700" aria-hidden="true" />
      <h2 className="font-semibold text-slate-900">Añade tu primera cuenta</h2>
      <p className="max-w-sm text-sm text-slate-500">Anota el saldo y la fecha que ves en tu banco. Cada fecha que guardes se añadirá al historial.</p>
      <button className="primary-action" onClick={() => open('new')}>Añadir cuenta</button>
    </section>}
    {!loading && !error && mode !== 'batch' && [...groups].map(([key, rows]) => <section key={key} className="surface overflow-hidden">
      <div className="flex items-center gap-3 border-b border-slate-100 p-4 sm:px-5">
        {rows[0].kind === 'BANK' ? <Landmark size={19} className="shrink-0 text-emerald-700" aria-hidden="true" />
          : <Wallet size={19} className="shrink-0 text-emerald-700" aria-hidden="true" />}
        <div className="min-w-0 break-words">
          <h2 className="font-semibold text-slate-900">{rows[0].institution}</h2>
          <p className="text-xs text-slate-500">{rows[0].kind === 'BANK' ? 'Banco' : 'Efectivo en bróker'}</p>
        </div>
      </div>
      <div className="divide-y divide-slate-100 px-4 sm:px-5">
        {rows.map(account => <AccountRow key={account.id} account={account} />)}
      </div>
    </section>)}
  </main>
}

function AccountRow({ account }: { account: CashAccount }) {
  const latest = account.history[0]
  return <details className="py-3">
    <summary className="cursor-pointer rounded text-sm text-slate-700 focus-visible:outline-2 focus-visible:outline-emerald-600">
      <span className="ml-1 inline-flex w-[calc(100%-1.5rem)] min-w-0 flex-wrap items-baseline justify-between gap-x-4 gap-y-1 align-middle">
        <span className="min-w-0 break-words font-medium text-slate-900">{account.name} <span className="text-xs text-slate-500">{account.currency}</span></span>
        <span className="flex flex-wrap items-baseline gap-x-3 gap-y-1">
          <span className="font-semibold tabular-nums text-slate-900">{wealthMoney(latest.amount, account.currency)}</span>
          <span className="text-xs text-slate-500">{wealthDate(latest.date)}</span>
        </span>
      </span>
    </summary>
    <ul className="mt-3 space-y-2 border-l-2 border-slate-100 pl-4 text-sm">
      {account.history.map(balance => <li key={balance.date} className="flex flex-wrap justify-between gap-2 text-slate-600">
        <time dateTime={balance.date}>{wealthDate(balance.date)}</time>
        <span className="tabular-nums">{wealthMoney(balance.amount, account.currency)}</span>
      </li>)}
    </ul>
  </details>
}
