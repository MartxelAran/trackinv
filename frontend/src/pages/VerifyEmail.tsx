import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import AccountAccessCard from '../components/AccountAccessCard'
import { verifyEmail } from '../services/securityService'
import { getImportErrorMessage } from '../services/importService'

export default function VerifyEmail() {
  const [token] = useState(() => new URLSearchParams(window.location.hash.slice(1)).get('token') ?? '')
  const [busy, setBusy] = useState(false)
  const [done, setDone] = useState(false)
  const [error, setError] = useState<string | null>(null)
  useEffect(() => { window.history.replaceState(null, '', '/verify-email') }, [])
  async function confirm() {
    setBusy(true); setError(null)
    try { await verifyEmail(token); setDone(true) }
    catch (failure) { setError(getImportErrorMessage(failure)) }
    finally { setBusy(false) }
  }
  return <AccountAccessCard>
    <h1 className="mt-7 text-xl font-semibold text-slate-900">{done ? 'Email confirmado' : 'Confirma tu email'}</h1>
    <p role="status" className="mt-3 text-sm leading-6 text-slate-600">{done ? 'Ya puedes iniciar sesión y acceder a tus carteras.' : token ? 'Pulsa el botón para confirmar tu dirección de correo. El enlace solo puede utilizarse una vez.' : 'Abre el enlace que te hemos enviado por correo. Si ha caducado, solicita otro desde la pantalla de acceso.'}</p>
    {error && <p role="alert" className="mt-4 rounded-xl bg-red-50 p-3 text-sm text-red-800">{error}</p>}
    {token && !done && <button disabled={busy} onClick={() => void confirm()} className="mt-6 w-full rounded-xl bg-emerald-600 px-4 py-3 text-sm font-semibold text-white disabled:opacity-50">{busy ? 'Confirmando…' : 'Confirmar mi email'}</button>}
    <Link to="/login" className="mt-5 block text-center text-sm font-semibold text-emerald-700">Ir al acceso</Link>
  </AccountAccessCard>
}
