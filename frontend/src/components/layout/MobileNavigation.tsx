import { useEffect, useRef } from 'react'
import { FilePlus2, LayoutDashboard, Menu, Wallet, X } from 'lucide-react'
import { NavLink } from 'react-router-dom'
import Brand from './Brand'
import { NavigationContent } from './Sidebar'
export function MobileMenu({ onClose }: { onClose: () => void }) {
  const dialog = useRef<HTMLDialogElement>(null)
  useEffect(() => {
    const element = dialog.current
    const previousFocus = document.activeElement
    element?.showModal()
    const media = window.matchMedia('(min-width: 1024px)')
    function resize() { if (media.matches) onClose() }
    media.addEventListener('change', resize)
    return () => {
      media.removeEventListener('change', resize)
      element?.close()
      if (previousFocus instanceof HTMLElement && previousFocus.isConnected && previousFocus.getClientRects().length) previousFocus.focus({ preventScroll: true })
    }
  }, [onClose])
  return <dialog ref={dialog} id="mobile-navigation" aria-label="Menú de navegación" onKeyDown={event => { if (event.key === 'Escape') { event.preventDefault(); onClose() } }} onCancel={event => { event.preventDefault(); onClose() }} onClick={event => {
    if (event.target !== event.currentTarget) return
    const bounds = event.currentTarget.getBoundingClientRect()
    if (event.clientX > bounds.right || event.clientX < bounds.left || event.clientY < bounds.top || event.clientY > bounds.bottom) onClose()
  }} className="fixed inset-y-0 left-0 m-0 h-dvh max-h-dvh w-[min(320px,90vw)] max-w-none border-0 bg-white p-5 text-slate-900 backdrop:bg-slate-950/40"><div className="flex h-full flex-col"><div className="flex shrink-0 items-center justify-between gap-2"><Brand /><button onClick={onClose} aria-label="Cerrar menú" className="rounded-lg p-2 text-slate-500"><X size={20} /></button></div><NavigationContent onNavigate={onClose} /></div></dialog>
}
export default function MobileNavigation({ open, onOpen }: { open: boolean; onOpen: () => void }) {
  return <nav aria-label="Accesos rápidos" className="mobile-bar fixed inset-x-0 bottom-0 z-30 grid grid-cols-4 border-t border-slate-200 bg-white/95 px-2 backdrop-blur-xl lg:hidden">{([{ to: '/dashboard', label: 'Resumen', icon: LayoutDashboard }, { to: '/portfolio', label: 'Cartera', icon: Wallet }, { to: '/import', label: 'Añadir', icon: FilePlus2 }]).map(({ to, label, icon: Icon }) => <NavLink key={to} to={to} className={({ isActive }) => `flex min-h-16 flex-col items-center justify-center gap-1 text-[10px] font-medium ${isActive ? 'text-emerald-700' : 'text-slate-500'}`}><Icon size={20} strokeWidth={1.8} />{label}</NavLink>)}<button onClick={onOpen} aria-expanded={open} aria-haspopup="dialog" aria-controls={open ? 'mobile-navigation' : undefined} className="flex min-h-16 flex-col items-center justify-center gap-1 text-[10px] font-medium text-slate-500"><Menu size={20} />Más</button></nav>
}
