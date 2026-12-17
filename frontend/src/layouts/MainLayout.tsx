
import { Outlet, useLocation, useNavigate } from 'react-router-dom'
import Sidebar from '../components/layout/Sidebar'
import Header from '../components/layout/Header'
import { useWorkspace } from '../contexts/WorkspaceContext'
import { Suspense, useCallback, useState } from 'react'
import MobileNavigation, { MobileMenu } from '../components/layout/MobileNavigation'
import WorkspaceTour from '../components/layout/WorkspaceTour'
import type { TourOrigin } from '../components/layout/WorkspaceTour'
import { sectionFor, wealthSection } from '../components/layout/navigation'

export default function MainLayout() {
  const { activePortfolio, user } = useWorkspace()
  const location = useLocation()
  const navigate = useNavigate()
  const isDashboard = location.pathname === '/dashboard'
  const isWealth = sectionFor(location.pathname) === wealthSection
  const tourKey = `trackinv:workspace-tour:${user?.id}`
  const [tourOpen, setTourOpen] = useState(() => {
    try { return localStorage.getItem(tourKey) !== 'true' } catch { return true }
  })
  const [compact, setCompact] = useState(() => {
    try { return localStorage.getItem('trackinv.sidebar-compact') === 'true' } catch { return false }
  })
  const [menuOpen, setMenuOpen] = useState(false)
  const closeMenu = useCallback(() => setMenuOpen(false), [])
  function dismissTour(origin: TourOrigin | null) {
    setTourOpen(false)
    try { localStorage.setItem(tourKey, 'true') } catch { /* The guide can still be dismissed for this visit. */ }
    if (!origin) return
    const previous = origin.location
    if (location.pathname !== previous.pathname || location.search !== previous.search || location.hash !== previous.hash || location.state !== previous.state) {
      void navigate(previous, { replace: true, state: previous.state })
    }
    requestAnimationFrame(() => window.scrollTo({ top: origin.scrollY, left: origin.scrollX, behavior: 'instant' }))
  }
  function toggleCompact() {
    const next = !compact
    setCompact(next)
    try { localStorage.setItem('trackinv.sidebar-compact', String(next)) } catch { /* Navigation remains available without storage. */ }
  }
  return (
    <div className={`flex min-h-dvh bg-slate-50 ${isDashboard ? 'dashboard-layout' : ''}`}>
      <a href="#workspace-content" className="fixed left-4 top-4 z-50 -translate-y-24 rounded-xl bg-emerald-700 px-4 py-3 text-sm text-white focus:translate-y-0">Saltar al contenido</a>
      <Sidebar compact={compact} onToggle={toggleCompact} />

      <div className="workspace-main min-w-0 flex-1">
        <Header onOpenTour={() => setTourOpen(true)} />
        <div id="workspace-content" className="workspace-content" tabIndex={-1}>{activePortfolio || isWealth ? <div className="workspace-page" key={isWealth ? 'wealth' : activePortfolio?.id}><Suspense fallback={<div className="page-shell" role="status"><p className="text-sm text-slate-500">Cargando página…</p><div aria-hidden="true" className="surface h-64 animate-pulse" /></div>}><Outlet /></Suspense></div> : <p className="p-8 text-sm text-slate-500">Crea una cartera para empezar a registrar tus inversiones.</p>}</div>
        <MobileNavigation open={menuOpen} onOpen={() => setMenuOpen(true)} />
        {menuOpen && <MobileMenu onClose={closeMenu} />}
      </div>
      {tourOpen && <WorkspaceTour hasPortfolio={Boolean(activePortfolio)} onDismiss={dismissTour} />}
    </div>
  )
}
