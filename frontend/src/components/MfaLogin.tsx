import { useState } from 'react'
import type { FormEvent } from 'react'
import AccountAccessCard from './AccountAccessCard'
import { useWorkspace } from '../contexts/WorkspaceContext'
import { getImportErrorMessage } from '../services/importService'

export default function MfaLogin({ onBack }: { onBack: () => void }) {
  const { completeMfa } = useWorkspace()
  const [recovery, setRecovery] = useState(false)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)
  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault(); if (busy) return
    const code = String(new FormData(event.currentTarget).get('code')).trim()
    setBusy(true); setError(null)
    try { await completeMfa(code) }
    catch (failure) { setError(getImportErrorMessage(failure)) }
    finally { setBusy(false) }
  }
  return <AccountAccessCard>
    <h1 className="mt-7 text-xl font-semibold text-slate-900">{recovery ? 'Recuperar el acceso' : 'Verificación en dos pasos'}</h1>
    <p className="mt-3 text-sm leading-6 text-slate-600">{recovery ? 'Introduce uno de los códigos que guardaste al activar el segundo factor. Solo se puede usar una vez.' : 'Introduce el código de 6 dígitos de tu aplicación autenticadora. Este paso de acceso caduca en 5 minutos.'}</p>
    <form key={String(recovery)} onSubmit={event => void submit(event)} className="mt-5 space-y-4">
      <label className="block text-sm text-slate-700">{recovery ? 'Código de recuperación' : 'Código de la aplicación'}<input name="code" required autoFocus autoComplete="one-time-code" inputMode={recovery ? 'text' : 'numeric'} pattern={recovery ? undefined : '[0-9]{6}'} maxLength={recovery ? 64 : 6} className="mt-2 w-full rounded-xl border border-slate-300 bg-white p-3 font-mono text-lg text-slate-900" /></label>
      {error && <p role="alert" className="rounded-xl bg-red-50 p-3 text-sm text-red-800">{error}</p>}
      <button disabled={busy} className="w-full rounded-xl bg-emerald-600 p-3 text-sm font-semibold text-white disabled:opacity-50">{busy ? 'Comprobando…' : 'Verificar y entrar'}</button>
    </form>
    <button onClick={() => { setRecovery(value => !value); setError(null) }} className="mt-5 block text-sm font-semibold text-emerald-700">{recovery ? 'Usar mi aplicación' : 'Usar un código de recuperación'}</button>
    <button onClick={onBack} className="mt-4 text-sm text-slate-500">Volver al acceso</button>
  </AccountAccessCard>
}
