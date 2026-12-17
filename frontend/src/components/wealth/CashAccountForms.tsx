import { useState } from 'react'
import CalendarField from '../CalendarField'
import { createCashAccount, saveCashBalances } from '../../services/wealthService'
import { getImportErrorMessage } from '../../services/importService'
import { localToday } from '../../utils/dates'
import { wealthDate, wealthMoney } from '../../utils/wealthFormat'
import type { AccountKind, CashAccount } from '../../types/wealth'

const field = 'mt-1 block w-full min-w-0 rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900'
const label = 'text-xs font-medium text-slate-700'
const amountPattern = '[0-9]{1,12}([.,][0-9]{1,4})?'

interface FormActions {
  onCancel: () => void
  onSaved: (message: string) => void
}

export function NewAccountForm({ onCancel, onSaved }: FormActions) {
  const [kind, setKind] = useState<AccountKind>('BANK')
  const [date, setDate] = useState(localToday)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')

  return <form className="surface space-y-4 p-4 sm:p-5" onSubmit={async event => {
    event.preventDefault()
    const data = new FormData(event.currentTarget)
    setBusy(true)
    setError('')
    try {
      await createCashAccount({
        kind, date, name: String(data.get('name')).trim(), institution: String(data.get('institution')).trim(),
        currency: String(data.get('currency')).toUpperCase(), amount: String(data.get('amount')).replace(',', '.'),
      })
      onSaved('Cuenta añadida.')
    } catch (failure) {
      setError(getImportErrorMessage(failure))
      setBusy(false)
    }
  }}>
    <h2 className="text-base font-semibold text-slate-900">Añadir cuenta</h2>
    <fieldset disabled={busy} className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
      <label className={label}>Tipo
        <select className={field} value={kind} onChange={event => setKind(event.target.value === 'BROKER' ? 'BROKER' : 'BANK')}>
          <option value="BANK">Cuenta bancaria</option>
          <option value="BROKER">Efectivo en bróker</option>
        </select>
      </label>
      <label className={label}>{kind === 'BANK' ? 'Banco' : 'Bróker'}
        <input autoFocus className={field} name="institution" required maxLength={100} />
      </label>
      <label className={label}>Nombre de la cuenta
        <input className={field} name="name" required maxLength={100} placeholder={kind === 'BANK' ? 'Ej. Nómina' : 'Ej. Efectivo disponible'} />
      </label>
      <label className={label}>Saldo
        <input className={field} name="amount" required inputMode="decimal" pattern={amountPattern} placeholder="0,00" />
      </label>
      <label className={label}>Divisa
        <input className={`${field} uppercase`} name="currency" defaultValue="EUR" required maxLength={3} pattern="[A-Za-z]{3}" />
      </label>
      <CalendarField label="Fecha del saldo" labelClassName={label} className={field}
        required value={date} max={localToday()} onChange={setDate} />
    </fieldset>
    <SaveActions busy={busy} error={error} onCancel={onCancel} saveLabel="Guardar cuenta" />
  </form>
}

export function BalanceBatchForm({ accounts, onCancel, onSaved }: FormActions & { accounts: CashAccount[] }) {
  const [date, setDate] = useState(localToday)
  const [amounts, setAmounts] = useState<Record<number, string>>({})
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const changedRows = accounts.filter(account => amounts[account.id]?.trim())
  const willCorrect = changedRows.some(account => account.history.some(row => row.date === date))

  return <form className="surface space-y-4 p-4 sm:p-5" onSubmit={async event => {
    event.preventDefault()
    if (!changedRows.length) return
    setBusy(true)
    setError('')
    try {
      await saveCashBalances(date, changedRows.map(account => ({ accountId: account.id, amount: amounts[account.id].replace(',', '.') })))
      onSaved(changedRows.length === 1 ? 'Saldo guardado.' : 'Saldos guardados.')
    } catch (failure) {
      setError(getImportErrorMessage(failure))
      setBusy(false)
    }
  }}>
    <div>
      <h2 className="text-base font-semibold text-slate-900">Actualizar saldos</h2>
      <p className="mt-1 text-sm text-slate-500">Indica el saldo de las cuentas que quieras actualizar. Puedes dejar las demás en blanco.</p>
    </div>
    <fieldset disabled={busy} className="space-y-4">
      <CalendarField label="Fecha de los saldos" labelClassName={`${label} max-w-56`} className={field}
        required value={date} max={localToday()} onChange={setDate} />
      <div className="divide-y divide-slate-100 border-y border-slate-100">
        {accounts.map(account => {
          const previous = account.history.find(row => row.date <= date)
          return <label key={account.id} className="grid items-center gap-2 py-3 sm:grid-cols-[1fr_12rem]">
            <span className="min-w-0 break-words">
              <span className="block text-sm font-medium text-slate-900">{account.name} · {account.institution} ({account.currency})</span>
              <span className="block text-xs text-slate-500">{previous
                ? `${wealthMoney(previous.amount, account.currency)} · ${wealthDate(previous.date)}` : 'Sin saldo registrado hasta esa fecha'}</span>
            </span>
            <input className={`${field} mt-0`} aria-label={`Saldo en ${account.currency} de ${account.name} en ${account.institution}`}
              inputMode="decimal" pattern={amountPattern} placeholder="Nuevo saldo" value={amounts[account.id] ?? ''}
              onChange={event => setAmounts(current => ({ ...current, [account.id]: event.target.value }))} />
          </label>
        })}
      </div>
    </fieldset>
    {willCorrect && <p className="text-sm text-amber-800">Se corregirán los saldos que ya estén guardados para esa fecha.</p>}
    <SaveActions busy={busy} disabled={!changedRows.length} error={error} onCancel={onCancel} saveLabel="Guardar saldos" />
  </form>
}

function SaveActions({ busy, disabled, error, onCancel, saveLabel }: {
  busy: boolean; disabled?: boolean; error: string; onCancel: () => void; saveLabel: string
}) {
  return <>
    {error && <p role="alert" className="rounded-lg bg-red-50 p-3 text-sm text-red-800">{error}</p>}
    <div className="flex flex-wrap gap-2">
      <button className="primary-action" disabled={busy || disabled}>{busy ? 'Guardando…' : saveLabel}</button>
      <button type="button" className="secondary-action" disabled={busy} onClick={onCancel}>Cancelar</button>
    </div>
  </>
}
