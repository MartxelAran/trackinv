import { useEffect, useId, useRef, useState } from 'react'
import { ChevronRight, ChevronUp, LoaderCircle, LogOut } from 'lucide-react'
import { useNavigate } from 'react-router-dom'
import { useWorkspace } from '../../contexts/WorkspaceContext'
import { getImportErrorMessage } from '../../services/importService'
import ThemeSelector from './ThemeSelector'
import { accountPages } from './navigation'

export default function ProfileMenu({ compact = false, onSignedOut }: { compact?: boolean; onSignedOut?: () => void }) {
  const { user, signOut } = useWorkspace()
  const navigate = useNavigate()
  const [open, setOpen] = useState(false)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const id = useId()
  const root = useRef<HTMLDivElement>(null)
  const trigger = useRef<HTMLButtonElement>(null)
  const logoutButton = useRef<HTMLButtonElement>(null)
  const menu = useRef<HTMLDivElement>(null)
  const pending = useRef(false)
  const initials = user?.displayName.split(' ').filter(Boolean).slice(0, 2).map(part => part[0]).join('').toUpperCase() ?? 'T'

  useEffect(() => {
    if (!open) return
    const selected = menu.current?.querySelector<HTMLButtonElement>('[role="menuitemradio"][aria-checked="true"]')
    const focusTarget = selected ?? logoutButton.current
    focusTarget?.focus({ preventScroll: true })
    function outside(event: PointerEvent) {
      if (event.target instanceof Node && !root.current?.contains(event.target)) setOpen(false)
    }
    document.addEventListener('pointerdown', outside)
    return () => document.removeEventListener('pointerdown', outside)
  }, [open])

  function close() {
    setOpen(false)
    trigger.current?.focus({ preventScroll: true })
  }
  async function logout() {
    if (pending.current) return
    pending.current = true; setBusy(true); setError(null)
    try { await signOut(); onSignedOut?.() }
    catch (failure) { setError(getImportErrorMessage(failure)) }
    finally { pending.current = false; setBusy(false) }
  }

  return <div ref={root} className="relative shrink-0 border-t border-slate-100 pt-3">
    <button ref={trigger} type="button" aria-label="Abrir menú de perfil" aria-haspopup="menu" aria-expanded={open} aria-controls={open ? id : undefined}
      onClick={() => setOpen(current => !current)}
      onKeyDown={event => { if (['ArrowUp', 'ArrowDown', 'ArrowRight'].includes(event.key)) { event.preventDefault(); setOpen(true) } }}
      title={compact ? user?.displayName : undefined}
      className={`flex min-h-14 w-full items-center gap-2.5 rounded-xl text-left hover:bg-slate-50 ${open ? 'bg-slate-50' : ''} ${compact ? 'justify-center px-0' : 'px-2'}`}>
      <span className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-slate-100 text-xs font-semibold text-slate-700">{initials}</span>
      {!compact && <><span className="min-w-0 flex-1"><span className="block truncate text-xs font-semibold text-slate-800">{user?.displayName}</span><span className="mt-0.5 block truncate text-[10px] text-slate-500">{user?.email}</span></span><ChevronUp size={15} className={`shrink-0 text-slate-500 lg:hidden ${open ? 'rotate-180' : ''}`} /><ChevronRight size={15} className={`hidden shrink-0 text-slate-500 lg:block ${open ? 'rotate-180' : ''}`} /></>}
    </button>
    {open && <div ref={menu} id={id} role="menu" aria-label="Opciones de perfil"
      onKeyDown={event => {
        if (event.key === 'Escape' || event.key === 'ArrowLeft') { event.preventDefault(); event.stopPropagation(); close() }
        else if (event.key === 'Tab') close()
        else if (['ArrowDown', 'ArrowUp', 'Home', 'End'].includes(event.key)) {
          event.preventDefault()
          const items = [...event.currentTarget.querySelectorAll<HTMLButtonElement>('[role="menuitem"], [role="menuitemradio"]')].filter(item => !item.disabled)
          const index = items.indexOf(document.activeElement as HTMLButtonElement)
          const next = event.key === 'Home' ? 0 : event.key === 'End' ? items.length - 1 : (index + (event.key === 'ArrowDown' ? 1 : -1) + items.length) % items.length
          items[next]?.focus()
        }
      }}
      className={`absolute bottom-full left-0 z-40 mb-2 rounded-2xl border border-slate-200 bg-white p-2 shadow-xl ${compact ? 'w-64' : 'w-full'} lg:bottom-0 lg:left-[calc(100%+1.5rem)] lg:mb-0 lg:w-64`}>
      <div role="presentation" className="border-b border-slate-100 px-3 py-3"><p className="section-eyebrow">Tu cuenta</p><p className="mt-2 break-words text-sm font-semibold text-slate-800">{user?.displayName}</p><p className="mt-1 break-all text-xs text-slate-500">{user?.email}</p></div>
      <ThemeSelector />
      {accountPages.map(({ label, path, icon: Icon }) => (
        <button key={path} type="button" role="menuitem" onClick={() => { setOpen(false); onSignedOut?.(); navigate(path) }} className="mt-1 flex min-h-11 w-full items-center gap-2.5 rounded-xl px-3 text-left text-xs font-medium text-slate-700 hover:bg-slate-50"><Icon size={16} aria-hidden="true" />{label}</button>
      ))}
      <button ref={logoutButton} type="button" role="menuitem" disabled={busy} onClick={() => void logout()} className="mt-1 flex min-h-11 w-full items-center gap-2.5 rounded-xl px-3 text-left text-xs font-medium text-slate-700 hover:bg-red-50 hover:text-red-700 disabled:opacity-40">
        {busy ? <LoaderCircle size={16} className="animate-spin" /> : <LogOut size={16} />}{busy ? 'Cerrando sesión…' : 'Cerrar sesión'}
      </button>
      {error && <p role="alert" className="break-words px-3 pb-2 text-xs text-red-700">{error}</p>}
    </div>}
  </div>
}
