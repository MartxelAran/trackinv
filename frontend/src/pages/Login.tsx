import { useEffect, useRef, useState } from 'react'
import type { FormEvent } from 'react'
import { Link, useLocation, useNavigate } from 'react-router-dom'
import axios from 'axios'
import { Eye, EyeOff, FolderHeart, LoaderCircle, LockKeyhole, ShieldCheck } from 'lucide-react'
import { useWorkspace } from '../contexts/WorkspaceContext'
import { getImportErrorMessage } from '../services/importService'
import Brand from '../components/layout/Brand'
import MfaLogin from '../components/MfaLogin'
import ResendVerification from '../components/ResendVerification'

const inputClass = 'mt-1.5 w-full rounded-xl border border-slate-300 bg-white px-3 py-3 text-sm focus:border-emerald-500 focus:outline-none focus:ring-2 focus:ring-emerald-100'
const minPasswordLength = 12
export default function Login() {
  const { status, signIn, setup, register, authNotice } = useWorkspace()
  const location = useLocation()
  const navigate = useNavigate()
  const initialSetup = !status?.initialized
  const registrationPage = !initialSetup && location.pathname === '/register'
  const registering = registrationPage && Boolean(status?.registrationEnabled)
  const mode = initialSetup ? 'setup' : registering ? 'register' : 'login'
  const [busy, setBusy] = useState(false)
  const [visible, setVisible] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [success, setSuccess] = useState<string | null>(null)
  const [registeredEmail, setRegisteredEmail] = useState('')
  const [secondFactor, setSecondFactor] = useState(false)
  const [cooldown, setCooldown] = useState<{ mode: string; until: number } | null>(null)
  const [now, setNow] = useState(Date.now)
  const pending = useRef(false)
  useEffect(() => {
    if (!cooldown) return
    const timer = window.setInterval(() => setNow(Date.now()), 1000)
    return () => window.clearInterval(timer)
  }, [cooldown])
  const remaining = cooldown?.mode === mode ? Math.max(0, Math.ceil((cooldown.until - now) / 1000)) : 0
  const creating = initialSetup || registering
  function switchForm() { setError(null); setVisible(false); setSuccess(null) }
  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (pending.current || remaining > 0) return
    const data = new FormData(event.currentTarget)
    const email = String(data.get('email')).trim().toLowerCase()
    const password = String(data.get('password'))
    setError(null); setSuccess(null)
    if (creating && new TextEncoder().encode(password).length > 72) { setError('La contraseña supera los 72 bytes UTF-8. Utiliza una más corta.'); return }
    if (registering && (password !== data.get('passwordConfirmation') || Array.from(password).length < minPasswordLength)) { setError(`Comprueba que ambas contraseñas coinciden y tienen al menos ${minPasswordLength} caracteres.`); return }
    pending.current = true; setBusy(true)
    try {
      if (initialSetup) await setup({ email, password, displayName: String(data.get('displayName')).trim(), setupToken: String(data.get('setupToken')), claimExistingData: data.get('claim') === 'on' })
      else if (registering) {
        await register({ email, password, displayName: String(data.get('displayName')).trim() })
        setRegisteredEmail(email); setSuccess('Revisa tu correo y confirma el email antes de iniciar sesión. El enlace caduca en 24 horas.'); setVisible(false)
        navigate('/login', { replace: true })
      } else if (!await signIn(email, password)) setSecondFactor(true)
    } catch (failure) {
      setError(getImportErrorMessage(failure))
      if (axios.isAxiosError(failure) && failure.response?.status === 429) {
        const seconds = Number(failure.response.headers['retry-after'])
        if (Number.isFinite(seconds) && seconds > 0) { const current = Date.now(); setNow(current); setCooldown({ mode, until: current + Math.min(seconds, 3600) * 1000 }) }
      }
    } finally { pending.current = false; setBusy(false) }
  }
  if (secondFactor) return <MfaLogin onBack={() => { setSecondFactor(false); setVisible(false); setError(null) }} />
  return <main className="min-h-dvh bg-white">
    <div className="grid min-h-dvh w-full grid-rows-[auto_1fr] lg:grid-cols-[minmax(0,1.05fr)_minmax(420px,0.95fr)] lg:grid-rows-1">
      <section className="login-story flex flex-col justify-between p-6 text-white sm:p-10 lg:p-14 xl:p-20">
        <Brand inverse /><p className="mt-5 text-lg font-medium tracking-tight text-white lg:hidden">Tus inversiones, a tu ritmo.</p>
        <div className="relative z-10 my-16 hidden max-w-lg lg:block"><p className="text-[10px] font-medium uppercase tracking-[0.2em] text-emerald-200/70">Cada inversión tiene una historia</p><h1 className="mt-5 text-3xl font-medium leading-[1.15] tracking-[-0.05em] sm:text-4xl xl:text-[52px]">Tu futuro.<br />Tus objetivos.<br /><span className="text-emerald-300">Tu perspectiva.</span></h1><p className="mt-5 max-w-sm text-sm leading-7 text-emerald-100/70">Un lugar para todas tus inversiones. Organiza cada cartera alrededor de lo que de verdad te importa.</p>
          <div className="mt-8 hidden space-y-2 sm:block">{['Mi futuro · Largo plazo', 'Próximos proyectos · Corto plazo', 'Para mi hijo · Ahorro familiar'].map(name => <div key={name} className="flex items-center gap-3 rounded-xl border border-white/10 bg-white/5 px-4 py-3 text-xs text-emerald-50"><FolderHeart size={17} className="text-emerald-300" />{name}</div>)}</div>
        </div><p className="relative z-10 hidden items-center gap-2 text-[11px] text-emerald-100/60 lg:flex"><ShieldCheck size={15} />Un espacio personal para tus inversiones.</p>
      </section>
      <section className="mx-auto flex w-full max-w-lg flex-col justify-center p-6 sm:p-10 lg:p-14">
        <LockKeyhole size={27} className="text-emerald-600" />
        <h2 className="mt-5 text-2xl font-semibold text-slate-900">{initialSetup ? 'Crea tu cuenta privada' : registrationPage ? 'Crear tu cuenta' : 'Bienvenido de nuevo'}</h2>
        <p className="mt-2 text-sm leading-6 text-slate-500">{initialSetup ? 'Configura el acceso a tu instalación de Trackinv. Esta alta solo está disponible una vez.' : registering ? 'Empieza con una cartera vacía y privada. Después podrás crear más carteras o importar tus inversiones.' : 'Inicia sesión para acceder a tus carteras.'}</p>
        {authNotice && !registering && <p role="status" className="mt-4 rounded-xl bg-amber-50 p-3 text-xs text-amber-800">{authNotice}</p>}
        {success && <p role="status" className="mt-4 rounded-xl bg-emerald-50 p-3 text-sm text-emerald-800">{success}</p>}
        {registrationPage && !registering ? <div role="status" className="mt-6 rounded-xl bg-slate-50 p-4 text-sm text-slate-600">El registro no está habilitado en esta instalación.<Link to="/login" className="mt-3 block font-semibold text-emerald-700">Volver al acceso</Link></div> : initialSetup && !status?.setupConfigured ? <div role="status" className="mt-6 rounded-xl border border-amber-200 bg-amber-50 p-4 text-sm leading-6 text-amber-900"><p className="font-semibold">Activa la configuración inicial</p><p className="mt-2">Configura una clave aleatoria de al menos 24 caracteres en <code>TRACKINV_SETUP_TOKEN</code> en el entorno del backend y reinícialo. Después recarga esta página.</p><p className="mt-2">La clave protege la creación de la cuenta que recibirá los datos existentes. El registro de otras cuentas se habilita después de esta configuración.</p></div> : <form key={mode} onSubmit={event => void submit(event)} className="mt-7">
          <fieldset disabled={busy} className="space-y-4 disabled:opacity-60">
            {creating && <label className="block text-sm font-medium text-slate-700">Tu nombre<input name="displayName" required maxLength={100} autoComplete="name" className={inputClass} /></label>}
            <label className="block text-sm font-medium text-slate-700">Email<input name="email" type="email" defaultValue={registeredEmail} required maxLength={254} autoComplete="username" className={inputClass} /></label>
            <label className="block text-sm font-medium text-slate-700">Contraseña<span className="relative block"><input name="password" type={visible ? 'text' : 'password'} required minLength={creating ? minPasswordLength : undefined} maxLength={72} autoComplete={creating ? 'new-password' : 'current-password'} className={`${inputClass} pr-12`} /><button type="button" aria-label={visible ? 'Ocultar contraseña' : 'Mostrar contraseña'} onClick={() => setVisible(current => !current)} className="absolute inset-y-0 right-1 my-auto flex h-11 w-11 items-center justify-center rounded-lg text-slate-500">{visible ? <EyeOff size={18} /> : <Eye size={18} />}</button></span>{creating && <span className="mt-1 block text-xs font-normal text-slate-500">Al menos {minPasswordLength} caracteres. Utiliza una contraseña única.</span>}</label>
            {registering && <label className="block text-sm font-medium text-slate-700">Repetir contraseña<input name="passwordConfirmation" type={visible ? 'text' : 'password'} required minLength={minPasswordLength} maxLength={72} autoComplete="new-password" className={inputClass} /></label>}
            {initialSetup && <><label className="block text-sm font-medium text-slate-700">Clave de configuración<input name="setupToken" type="password" required maxLength={200} autoComplete="off" className={inputClass} /><span className="mt-1 block text-xs font-normal text-slate-500">La clave que has guardado en TRACKINV_SETUP_TOKEN.</span></label><label className="flex items-start gap-3 text-xs leading-5 text-slate-600"><input type="checkbox" name="claim" required className="mt-1 accent-emerald-600" />Confirmo que los datos ya registrados en esta instalación son míos y quiero conservarlos en «Mi cartera actual» dentro de esta cuenta.</label></>}
            {error && <p role="alert" className="rounded-xl border border-red-200 bg-red-50 p-3 text-sm text-red-800">{error}</p>}
            <button type="submit" disabled={remaining > 0} className="flex w-full items-center justify-center gap-2 rounded-xl bg-emerald-600 px-4 py-3 text-sm font-semibold text-white hover:bg-emerald-700 disabled:cursor-not-allowed disabled:opacity-50">{busy && <LoaderCircle size={17} className="animate-spin" />}{busy ? 'Comprobando…' : remaining > 0 ? `Reintentar en ${remaining} s` : initialSetup ? 'Crear cuenta y conservar mis datos' : registering ? 'Crear mi cuenta' : 'Entrar a mis carteras'}</button>
          </fieldset>
        </form>}
        {!initialSetup && !registrationPage && status?.registrationEnabled && <p className="mt-5 text-center text-sm text-slate-500">¿Todavía no tienes cuenta? <Link to="/register" onClick={switchForm} className="font-semibold text-emerald-700">Crear cuenta</Link></p>}
        {registering && <p className="mt-5 text-center text-sm text-slate-500">¿Ya tienes cuenta? <Link to="/login" onClick={switchForm} className="font-semibold text-emerald-700">Iniciar sesión</Link></p>}
        {!creating && <ResendVerification />}
        <p className="mt-6 text-xs leading-5 text-slate-400">Sesiones de {Math.round((status?.sessionIdleSeconds ?? 1800) / 60)} minutos sin actividad y un máximo de {Math.round((status?.sessionAbsoluteSeconds ?? 28800) / 3600)} horas desde el acceso. {registering ? 'Recibirás un enlace para confirmar tu email antes de acceder.' : 'La recuperación de contraseña por correo todavía no está disponible.'}</p>
      </section>
    </div>
  </main>
}
