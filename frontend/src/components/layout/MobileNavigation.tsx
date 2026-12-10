import { useEffect, useRef } from 'react'
import { Menu, X } from 'lucide-react'
import { Link, useLocation } from 'react-router-dom'
import Brand from './Brand'
import { NavigationContent } from './Sidebar'
import { addOperation, navigation, sectionFor } from './navigation'

const shortcuts = [navigation[0], navigation[1], { ...addOperation, label: 'Añadir' }]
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
  const { pathname } = useLocation()
  const activePath = sectionFor(pathname)?.path ?? pathname
  const insideMore = !shortcuts.some(item => item.path === activePath)
  return (
    <nav aria-label="Accesos rápidos" className="mobile-bar fixed inset-x-0 bottom-0 z-30 grid grid-cols-4 border-t border-slate-200 bg-white/95 px-2 backdrop-blur-xl lg:hidden">
      {shortcuts.map(({ path, label, icon: Icon }) => (
        <Link key={path} to={path} aria-current={pathname === path ? 'page' : activePath === path ? 'location' : undefined}
          className={`flex min-h-16 flex-col items-center justify-center gap-1 text-[10px] font-medium ${activePath === path ? 'text-emerald-700' : 'text-slate-500'}`}>
          <Icon size={20} strokeWidth={1.8} aria-hidden="true" />{label}
        </Link>
      ))}
      <button type="button" onClick={onOpen} aria-expanded={open} aria-haspopup="dialog" aria-controls={open ? 'mobile-navigation' : undefined} className={`flex min-h-16 flex-col items-center justify-center gap-1 text-[10px] font-medium ${insideMore ? 'text-emerald-700' : 'text-slate-500'}`}>
        <Menu size={20} aria-hidden="true" />Más
      </button>
    </nav>
  )
}
