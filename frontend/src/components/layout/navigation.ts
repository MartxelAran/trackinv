import { Activity, ArrowLeftRight, CalendarDays, ChartNoAxesCombined, FileUp, LayoutDashboard, Target, Wallet, Star, Archive, ChartLine } from 'lucide-react'
export const navigationGroups = [
  { title: 'Mi patrimonio', items: [
    { label: 'Resumen', path: '/dashboard', icon: LayoutDashboard },
    { label: 'Mi cartera', path: '/portfolio', icon: Wallet },
    { label: 'Transacciones', path: '/transactions', icon: ArrowLeftRight },
    { label: 'Análisis', path: '/analysis', icon: ChartNoAxesCombined },
    { label: 'Evolución', path: '/evolution', icon: ChartLine },
  ] },
  { title: 'Planificación', items: [
    { label: 'Objetivos y rebalanceo', path: '/planning', icon: Target },
    { label: 'Aportaciones', path: '/contributions', icon: CalendarDays },
  ] },
  { title: 'Herramientas', items: [
    { label: 'Cotizaciones', path: '/market-status', icon: Activity },
    { label: 'Importar datos', path: '/import', icon: FileUp },
    { label: 'Seguimiento', path: '/watchlist', icon: Star },
    { label: 'Copias y exportación', path: '/backup', icon: Archive },
  ] },
]
