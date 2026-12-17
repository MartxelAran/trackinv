import { CircleHelp } from 'lucide-react'
import { NavLink, useLocation } from 'react-router-dom'
import { useWorkspace } from '../../contexts/WorkspaceContext'
import ContributionReminder from './ContributionReminder'
import PortfolioSwitcher from './PortfolioSwitcher'
import { accountPages, addOperation, sectionFor, wealthSection } from './navigation'

export default function Header({ onOpenTour }: { onOpenTour: () => void }) {
  const { activePortfolio } = useWorkspace()
  const { pathname } = useLocation()
  const section = sectionFor(pathname)
  const title = section?.label ?? (pathname === addOperation.path
    ? addOperation.label
    : accountPages.find(page => page.path === pathname)?.label)
  return (
    <header className="workspace-header relative z-20 border-b border-slate-200/80 bg-white/95 backdrop-blur-xl lg:sticky lg:top-0">
      <div className="grid grid-cols-[minmax(0,1fr)_auto] items-center gap-x-3 gap-y-2 px-4 py-3 sm:px-6 lg:grid-cols-[minmax(0,1fr)_auto_auto] xl:px-9">
        <p className="truncate text-sm font-semibold text-slate-800">{title}</p>
        <div className="flex items-center gap-1 lg:order-last">
          <button type="button" onClick={onOpenTour} aria-label="Abrir guía de Trackinv" aria-haspopup="dialog" title="Guía de Trackinv" className="flex size-11 items-center justify-center rounded-xl text-slate-600 hover:bg-slate-50 hover:text-emerald-700">
            <CircleHelp size={20} aria-hidden="true" />
          </button>
          {activePortfolio && section !== wealthSection && <ContributionReminder key={activePortfolio.id} />}
        </div>
        {section !== wealthSection && <div data-tour-target="portfolio-switcher" className="col-span-2 min-w-0 lg:col-span-1"><PortfolioSwitcher /></div>}
      </div>
      {!!section?.pages.length && (
        <nav aria-label={`Vistas de ${section.label}`} data-tour-target="section-views" className="flex flex-wrap gap-x-4 border-t border-slate-100 px-4 sm:gap-x-6 sm:px-6 xl:px-9">
          {section.pages.map(({ label, path }) => (
            <NavLink key={path} to={path} end={path !== '/portfolio'} className={({ isActive }) => `inline-flex min-h-11 items-center border-b-2 px-1 text-sm font-medium hover:text-emerald-700 ${isActive ? 'border-emerald-600 text-emerald-700' : 'border-transparent text-slate-600'}`}>
              {label}
            </NavLink>
          ))}
        </nav>
      )}
    </header>
  )
}
