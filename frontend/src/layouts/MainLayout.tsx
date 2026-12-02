
import { Outlet, useLocation } from 'react-router-dom'
import Sidebar from '../components/layout/Sidebar'
import Header from '../components/layout/Header'
import { useWorkspace } from '../contexts/WorkspaceContext'
import { Suspense, useCallback, useState } from 'react'
import MobileNavigation, { MobileMenu } from '../components/layout/MobileNavigation'

export default function MainLayout() {
  const { activePortfolio } = useWorkspace()
  const isDashboard = useLocation().pathname === '/dashboard'
  const [compact, setCompact] = useState(() => {
    try { return localStorage.getItem('trackinv.sidebar-compact') === 'true' } catch { return false }
  })
  const [menuOpen, setMenuOpen] = useState(false)
  const closeMenu = useCallback(() => setMenuOpen(false), [])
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
        <Header menuOpen={menuOpen} onOpenMenu={() => setMenuOpen(true)} />
        <div id="workspace-content" className="workspace-content" tabIndex={-1}>{activePortfolio ? <div className="workspace-page" key={activePortfolio.id}><Suspense fallback={<div className="page-shell" role="status"><p className="text-sm text-slate-500">Cargando página…</p><div aria-hidden="true" className="surface h-64 animate-pulse" /></div>}><Outlet /></Suspense></div> : <p className="p-8 text-sm text-slate-500">Crea una cartera para empezar a registrar tus inversiones.</p>}</div>
        <MobileNavigation open={menuOpen} onOpen={() => setMenuOpen(true)} />
        {menuOpen && <MobileMenu onClose={closeMenu} />}
      </div>
    </div>
  )
}
