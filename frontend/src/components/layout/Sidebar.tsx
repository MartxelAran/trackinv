import { PanelLeftClose, PanelLeftOpen } from 'lucide-react'
import { NavLink } from 'react-router-dom'
import { navigationGroups } from './navigation'
import Brand from './Brand'
import ProfileMenu from './ProfileMenu'

export function NavigationContent({ compact = false, onNavigate }: { compact?: boolean; onNavigate?: () => void }) {
  return <>
    <nav aria-label="Navegación principal" className="sidebar-links min-h-0 flex-1 space-y-5 overflow-y-auto py-5">{navigationGroups.map(group => <div key={group.title}><p className={`mb-2 px-3 text-[9px] font-semibold uppercase tracking-[0.17em] text-slate-400 ${compact ? 'sr-only' : ''}`}>{group.title}</p><div className="space-y-1">{group.items.map(({ label, path, icon: Icon }) => <NavLink key={path} to={path} onClick={onNavigate} title={compact ? label : undefined} aria-label={label} className={({ isActive }) => `nav-link ${isActive ? 'nav-link-active' : ''} ${compact ? 'justify-center px-0' : ''}`}><Icon size={18} strokeWidth={1.7} className="shrink-0" /><span className={compact ? 'sr-only' : 'min-w-0'}>{label}</span></NavLink>)}</div></div>)}</nav>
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
