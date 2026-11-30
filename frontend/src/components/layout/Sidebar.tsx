
import {
  LayoutDashboard,
  Wallet,
  ArrowLeftRight,
  ChartNoAxesCombined,
  FileUp,
  Settings,
} from 'lucide-react'

import { NavLink } from 'react-router-dom'

const menuItems = [
  { label: 'Dashboard', path: '/dashboard', icon: LayoutDashboard },
  { label: 'Mi portfolio', path: '/portfolio', icon: Wallet },
  { label: 'Transacciones', path: '/transactions', icon: ArrowLeftRight },
  { label: 'Análisis', path: '/analysis', icon: ChartNoAxesCombined },
  { label: 'Importar datos', path: '/import', icon: FileUp },
]

export default function Sidebar() {
  return (
    <aside className="sticky left-0 top-0 z-20 flex h-screen w-64 shrink-0 flex-col border-r border-slate-800 bg-slate-950 px-5 py-6 text-white">
      <div className="mb-12 flex items-center gap-3 px-2">
        <div className="flex h-10 w-10 items-center justify-center rounded-xl bg-emerald-500 text-xl font-bold text-slate-950">
          T
        </div>
        <div>
          <h1 className="text-xl font-bold tracking-tight">trackinv</h1>
          <p className="text-xs text-slate-400">Investment tracker</p>
        </div>
      </div>

      <p className="mb-4 px-3 text-xs font-semibold uppercase tracking-wider text-slate-500">
        General
      </p>

      <nav className="flex flex-col gap-2">
        {menuItems.map(({ label, path, icon: Icon }) => (
          <NavLink
            key={path}
            to={path}
            className={({ isActive }) =>
              `flex items-center gap-3 rounded-xl px-3 py-3 text-sm transition ${
                isActive
                  ? 'bg-emerald-500/10 font-semibold text-emerald-400'
                  : 'text-slate-400 hover:bg-slate-900 hover:text-white'
              }`
            }
          >
            <Icon size={19} />
            {label}
          </NavLink>
        ))}
      </nav>

      <div className="mt-auto">
        <div className="flex items-center gap-3 rounded-xl px-3 py-3 text-sm text-slate-400">
          <Settings size={19} />
          Configuración
        </div>

        <div className="mt-5 border-t border-slate-800 pt-5">
          <p className="px-3 text-xs text-slate-500">PERSONAL</p>
          <p className="mt-2 px-3 text-sm font-medium">Mi cuenta</p>
          <p className="px-3 text-xs text-slate-500">Versión MVP 0.1</p>
        </div>
      </div>
    </aside>
  )
}
