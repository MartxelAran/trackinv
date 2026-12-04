import { useState } from 'react'
import { resendVerification } from '../services/securityService'
import { getImportErrorMessage } from '../services/importService'

export default function ResendVerification() {
  const [open, setOpen] = useState(false)
  const [busy, setBusy] = useState(false)
  const [message, setMessage] = useState('')
  const [error, setError] = useState('')
  return <div className="mt-5 text-sm">
    <button onClick={() => setOpen(value => !value)} className="font-medium text-emerald-700">¿No has recibido el correo de confirmación?</button>
    {open && <form onSubmit={event => {
      event.preventDefault(); if (busy) return
      const email = String(new FormData(event.currentTarget).get('verificationEmail'))
      setBusy(true); setError(''); setMessage('')
      void resendVerification(email).then(() => setMessage('Si existe una cuenta pendiente, recibirás un enlace. Revisa también la carpeta de spam. Por seguridad, los envíos se separan al menos un minuto.'))
        .catch((failure: unknown) => setError(getImportErrorMessage(failure))).finally(() => setBusy(false))
    }} className="mt-3 space-y-3 rounded-xl border border-slate-200 p-4">
      <label className="block text-slate-600">Email de tu cuenta<input name="verificationEmail" type="email" required maxLength={254} autoComplete="email" className="mt-2 w-full rounded-lg border border-slate-300 bg-white p-3" /></label>
      <button disabled={busy} className="font-semibold text-emerald-700 disabled:opacity-50">{busy ? 'Solicitando…' : 'Reenviar confirmación'}</button>
      {message && <p role="status" className="text-xs leading-5 text-emerald-800">{message}</p>}
      {error && <p role="alert" className="text-xs text-red-800">{error}</p>}
    </form>}
  </div>
}
