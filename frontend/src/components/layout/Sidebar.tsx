import { PanelLeftClose, PanelLeftOpen } from 'lucide-react'
import { Link, NavLink, useLocation } from 'react-router-dom'
import { addOperation, navigation, sectionFor } from './navigation'
import Brand from './Brand'
import ProfileMenu from './ProfileMenu'

export function NavigationContent({ compact = false, onNavigate }: { compact?: boolean; onNavigate?: () => void }) {
  const { pathname } = useLocation()
  const section = sectionFor(pathname)
  return <>
    <nav aria-label="Navegación principal" className="min-h-0 flex-1 space-y-1 overflow-y-auto py-5">
      {navigation.map(({ label, path, icon: Icon }) => (
        <Link key={path} to={path} onClick={onNavigate} title={compact ? label : undefined}
          aria-current={pathname === path ? 'page' : section?.path === path ? 'location' : undefined}
          className={`nav-link ${section?.path === path ? 'nav-link-active' : ''} ${compact ? 'justify-center px-0' : ''}`}>
          <Icon size={18} strokeWidth={1.7} aria-hidden="true" />
          <span className={compact ? 'sr-only' : 'min-w-0'}>{label}</span>
        </Link>
      ))}
      <div className="mt-4 border-t border-slate-100 pt-4">
        <NavLink to={addOperation.path} end onClick={onNavigate} title={compact ? addOperation.label : undefined}
          className={({ isActive }) => `nav-link ${isActive ? 'nav-link-active' : 'text-emerald-700'} ${compact ? 'justify-center px-0' : ''}`}>
          <addOperation.icon size={18} strokeWidth={1.7} aria-hidden="true" />
          <span className={compact ? 'sr-only' : 'min-w-0'}>{addOperation.label}</span>
        </NavLink>
      </div>
    </nav>
    <ProfileMenu compact={compact} onSignedOut={onNavigate} />
  </>
}
export default function Sidebar({ compact, onToggle }: { compact: boolean; onToggle: () => void }) {
  return <aside aria-label="Barra lateral" className={`sticky top-0 z-30 hidden h-dvh shrink-0 flex-col border-r border-slate-200/80 bg-white px-4 py-6 lg:flex ${compact ? 'w-[84px]' : 'w-[248px]'}`}>
    <div className={`flex h-12 shrink-0 items-center gap-2 ${compact ? 'justify-center' : 'justify-between'}`}>
      {!compact && <Brand tagline={false} />}
      <button onClick={onToggle} aria-label={compact ? 'Ampliar navegación' : 'Plegar navegación'} title={compact ? 'Ampliar navegación' : 'Plegar navegación'} aria-expanded={!compact} className="flex h-9 w-9 shrink-0 items-center justify-center rounded-xl text-slate-500 hover:bg-slate-50 hover:text-slate-800">{compact ? <PanelLeftOpen size={19} /> : <PanelLeftClose size={19} />}</button>
    </div>
    <NavigationContent compact={compact} />
  </aside>
}
