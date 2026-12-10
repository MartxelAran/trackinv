import PortfolioSwitcher from './PortfolioSwitcher'
import { useLocation } from 'react-router-dom'
import { ChevronRight, CircleHelp, Menu } from 'lucide-react'
import { navigationGroups } from './navigation'

export default function Header({ menuOpen, onOpenMenu, onOpenTour }: { menuOpen: boolean; onOpenMenu: () => void; onOpenTour: () => void }) {
  const location = useLocation()
  const page = navigationGroups.flatMap(group => group.items).find(item => item.path === location.pathname)
  return (
    <header className="workspace-header relative z-20 grid grid-cols-[auto_minmax(0,1fr)_auto] items-center gap-x-3 gap-y-4 border-b border-slate-200/80 bg-white/95 px-4 py-4 backdrop-blur-xl sm:px-6 lg:sticky lg:top-0 lg:grid-cols-[minmax(0,1fr)_auto_auto] xl:px-9">
      <button onClick={onOpenMenu} aria-label="Abrir menú" aria-expanded={menuOpen} aria-haspopup="dialog" aria-controls={menuOpen ? 'mobile-navigation' : undefined} className="flex h-10 w-10 items-center justify-center rounded-xl border border-slate-200 text-slate-600 lg:hidden">
        <Menu size={20} />
      </button>
      <div className="min-w-0">
        <p className="flex items-center gap-1.5 text-[10px] text-slate-500"><span>Mi espacio</span><ChevronRight size={11} /><span className="truncate">{page?.label ?? 'Resumen'}</span></p>
        <p className="mt-1 text-sm font-semibold text-slate-900">Tus inversiones, a tu ritmo.</p>
      </div>
      <button type="button" onClick={onOpenTour} aria-label="Abrir guía de Trackinv" aria-haspopup="dialog" title="Guía de Trackinv" className="flex size-11 items-center justify-center rounded-xl text-slate-600 hover:bg-slate-50 hover:text-emerald-700">
        <CircleHelp size={20} aria-hidden="true" />
      </button>
      <div className="col-span-3 min-w-0 lg:col-span-1"><PortfolioSwitcher /></div>
    </header>
  )
}
