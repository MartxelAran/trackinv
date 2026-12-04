import { useEffect, useState } from 'react'
import type { FormEvent } from 'react'
import { Download, ShieldCheck } from 'lucide-react'
import * as security from '../services/securityService'
import type { Enrollment, SecurityStatus } from '../services/securityService'
import { getImportErrorMessage } from '../services/importService'

const field = 'mt-2 w-full rounded-xl border border-slate-300 bg-white p-3 text-sm text-slate-900'
const primary = 'rounded-xl bg-emerald-600 px-4 py-3 text-sm font-semibold text-white disabled:opacity-50'
export default function Security() {
  const [status, setStatus] = useState<SecurityStatus | null>(null)
  const [enrollment, setEnrollment] = useState<Enrollment | null>(null)
  const [codes, setCodes] = useState<string[]>([])
  const [saved, setSaved] = useState(false)
  const [operation, setOperation] = useState<'disable' | 'regenerate' | null>(null)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [message, setMessage] = useState('')
  useEffect(() => {
    let active = true
    security.securityStatus().then(value => { if (active) setStatus(value) })
      .catch((failure: unknown) => { if (active) setError(getImportErrorMessage(failure)) })
    return () => { active = false }
  }, [])
  async function submit(event: FormEvent<HTMLFormElement>, action: 'start' | 'enable' | 'disable' | 'regenerate') {
    event.preventDefault(); if (busy) return
    const form = event.currentTarget, data = new FormData(form)
    const password = String(data.get('password') ?? ''), code = String(data.get('code') ?? '').trim()
    setBusy(true); setError(null); setMessage('')
    try {
      if (action === 'start') setEnrollment(await security.enrollMfa(password))
      else if (action === 'enable') {
        setCodes((await security.enableMfa(code)).codes); setSaved(false); setEnrollment(null)
        setMessage('Segundo factor activado. Las otras sesiones deberán iniciar sesión de nuevo.')
      } else if (action === 'disable') {
        await security.disableMfa(password, code); setOperation(null); setMessage('Segundo factor desactivado. Las otras sesiones se han revocado.')
      } else {
        setCodes((await security.regenerateCodes(password, code)).codes); setSaved(false); setOperation(null)
        setMessage('Se han generado códigos nuevos. Los anteriores ya no sirven y las otras sesiones se han revocado.')
      }
      form.reset()
      setStatus(await security.securityStatus())
    } catch (failure) { setError(getImportErrorMessage(failure)) }
    finally { setBusy(false) }
  }
  function download() {
    const content = `Trackinv · Códigos de recuperación\n\n${codes.join('\n')}\n\nCada código solo sirve una vez. Guárdalos fuera de este dispositivo y no los compartas.\n`
    const url = URL.createObjectURL(new Blob([content], { type: 'text/plain;charset=utf-8' }))
    const link = document.createElement('a'); link.href = url; link.download = 'trackinv-codigos-recuperacion.txt'; link.click()
    window.setTimeout(() => URL.revokeObjectURL(url), 1000)
  }
  return <div className="mx-auto w-full max-w-3xl space-y-6 p-5 sm:p-8">
    <header><p className="section-eyebrow">Tu cuenta</p><h1 className="mt-2 text-2xl font-semibold tracking-tight text-slate-900">Seguridad</h1><p className="mt-2 text-sm text-slate-500">Controla cómo accedes a tus carteras.</p></header>
    {error && <div role="alert" className="rounded-xl bg-red-50 p-4 text-sm text-red-800">{error}{!status && <button className="ml-3 underline" onClick={() => window.location.reload()}>Reintentar</button>}</div>}
    {message && <p role="status" className="rounded-xl bg-emerald-50 p-4 text-sm text-emerald-800">{message}</p>}
    {!status ? <p className="text-sm text-slate-500">Cargando seguridad…</p> : <>
      <section className="rounded-2xl border border-slate-200 bg-white p-5 sm:p-6"><h2 className="font-semibold text-slate-900">Correo de la cuenta</h2><p className="mt-2 text-sm text-slate-600">{status.emailVerified ? 'Email confirmado o cuenta de confianza creada antes de activar la verificación por correo.' : 'Email pendiente de confirmación.'}</p></section>
      <section className="rounded-2xl border border-slate-200 bg-white p-5 sm:p-6">
        <div className="flex items-start gap-3"><ShieldCheck className="shrink-0 text-emerald-600" /><div><h2 className="font-semibold text-slate-900">Verificación en dos pasos</h2><p className="mt-2 text-sm leading-6 text-slate-600">Añade un código temporal de una aplicación autenticadora además de tu contraseña. Compatible con aplicaciones que admitan TOTP.</p></div></div>
        <p className="mt-4 text-sm font-medium text-slate-800">{status.mfaEnabled ? `Activada · ${status.recoveryCodesRemaining} códigos de recuperación disponibles` : 'Sin activar'}</p>
        {!status.mfaAvailable && <p role="status" className="mt-4 rounded-xl bg-amber-50 p-3 text-sm text-amber-800">La activación no está disponible en esta instalación. El administrador debe configurar la clave de cifrado del servidor.</p>}
        {codes.length > 0 ? <div className="mt-5 space-y-4 rounded-xl border border-amber-200 bg-amber-50 p-4">
          <h3 className="font-semibold text-slate-900">Guarda tus códigos de recuperación</h3><p className="text-sm leading-6 text-slate-700">Solo se muestran ahora. Cada código permite entrar una vez si pierdes el autenticador. Quien tenga tu contraseña y uno de estos códigos podrá acceder a tu cuenta.</p>
          <ul aria-label="Códigos de recuperación" className="space-y-2">{codes.map(code => <li key={code} className="break-all font-mono text-xs text-slate-900 sm:text-sm">{code}</li>)}</ul>
          <button onClick={download} className="flex items-center gap-2 text-sm font-semibold text-emerald-800"><Download size={17} />Descargar códigos</button>
          <label className="flex gap-2 text-sm text-slate-700"><input type="checkbox" checked={saved} onChange={event => setSaved(event.target.checked)} />He guardado los códigos en un lugar seguro</label>
          <button disabled={!saved} onClick={() => setCodes([])} className={primary}>He terminado</button>
        </div> : enrollment ? <form onSubmit={event => void submit(event, 'enable')} className="mt-5 space-y-4">
          <ol className="list-inside list-decimal space-y-3 text-sm leading-6 text-slate-700"><li>En tu aplicación autenticadora, añade una cuenta mediante clave manual.</li><li>Usa <strong>{enrollment.account}</strong> como nombre y elige una clave basada en tiempo (TOTP).</li><li>Copia esta clave secreta y guárdala en la aplicación. No la compartas.</li></ol>
          <div className="break-all rounded-xl bg-slate-50 p-4 font-mono text-sm text-slate-900" aria-label="Clave del autenticador">{enrollment.secret}</div>
          <button type="button" className="text-sm font-semibold text-emerald-700" onClick={() => { void navigator.clipboard.writeText(enrollment.secret).then(() => setMessage('Clave copiada.')).catch(() => setError('Selecciona y copia la clave manualmente.')) }}>Copiar clave</button>
          <label className="block text-sm text-slate-700">Código de la aplicación<input name="code" required inputMode="numeric" autoComplete="one-time-code" pattern="[0-9]{6}" maxLength={6} className={field} /></label>
          <p className="text-xs leading-5 text-slate-500">La configuración caduca en 10 minutos. No se activará hasta confirmar un código correcto.</p>
          <button disabled={busy} className={primary}>{busy ? 'Comprobando…' : 'Confirmar y activar'}</button><button type="button" disabled={busy} onClick={() => setEnrollment(null)} className="ml-4 text-sm text-slate-500">Cancelar</button>
        </form> : !status.mfaEnabled && status.mfaAvailable ? <form onSubmit={event => void submit(event, 'start')} className="mt-5 space-y-4">
          <label className="block text-sm text-slate-700">Confirma tu contraseña<input name="password" type="password" required autoComplete="current-password" maxLength={72} className={field} /></label>
          <button disabled={busy} className={primary}>{busy ? 'Comprobando…' : 'Configurar segundo factor'}</button>
        </form> : status.mfaEnabled && status.mfaAvailable && <div className="mt-5">
          {!operation ? <div className="flex flex-wrap gap-4"><button onClick={() => setOperation('regenerate')} className="text-sm font-semibold text-emerald-700">Generar códigos nuevos</button><button onClick={() => setOperation('disable')} className="text-sm font-medium text-red-700">Desactivar segundo factor</button></div> : <form key={operation} onSubmit={event => void submit(event, operation)} className="space-y-4">
            <p className="text-sm leading-6 text-slate-600">{operation === 'disable' ? 'Volverás a entrar solo con tu contraseña.' : 'Los códigos de recuperación anteriores dejarán de funcionar.'} Confirma tu contraseña y un código de la app o de recuperación.</p>
            <label className="block text-sm text-slate-700">Contraseña<input name="password" type="password" required autoComplete="current-password" maxLength={72} className={field} /></label>
            <label className="block text-sm text-slate-700">Código<input name="code" required autoComplete="one-time-code" maxLength={64} className={field} /></label>
            <button disabled={busy} className={primary}>{busy ? 'Comprobando…' : operation === 'disable' ? 'Confirmar desactivación' : 'Generar códigos'}</button><button type="button" disabled={busy} onClick={() => setOperation(null)} className="ml-4 text-sm text-slate-500">Cancelar</button>
          </form>}
        </div>}
      </section>
    </>}
  </div>
}
