
import { Bell, Search } from 'lucide-react'
import { useLocation } from 'react-router-dom'

const pageTitles: Record<string, { title: string; subtitle: string }> = {
  '/dashboard': {
    title: 'Dashboard',
    subtitle: 'Resumen general de tus inversiones',
  },
  '/portfolio': {
    title: 'Mi portfolio',
    subtitle: 'Consulta y gestiona tus activos',
  },
  '/transactions': {
    title: 'Transacciones',
    subtitle: 'Historial de compras, ventas y movimientos',
  },
  '/analysis': {
    title: 'Análisis',
    subtitle: 'Analiza la distribución y evolución de tu patrimonio',
  },
  '/import': {
    title: 'Importar datos',
    subtitle: 'Importa tus operaciones desde Excel o CSV',
  },
}

export default function Header() {
  const location = useLocation()
  const page = pageTitles[location.pathname] ?? pageTitles['/dashboard']

  return (
    <header className="flex h-20 items-center justify-between border-b border-slate-200 bg-white px-8">
      <div>
        <h2 className="text-lg font-semibold text-slate-900">
          {page.title}
        </h2>
        <p className="text-sm text-slate-500">{page.subtitle}</p>
      </div>

      <div className="flex items-center gap-4">
        <button className="rounded-lg p-2 text-slate-500 hover:bg-slate-100">
          <Search size={20} />
        </button>
        <button className="rounded-lg p-2 text-slate-500 hover:bg-slate-100">
          <Bell size={20} />
        </button>
      </div>
    </header>
  )
}
