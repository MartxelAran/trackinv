import { Archive, ChartNoAxesCombined, FilePlus2, Landmark, LayoutDashboard, ShieldCheck, Target, Wallet } from 'lucide-react'

export const wealthSection = { label: 'Patrimonio', path: '/wealth', icon: Landmark, pages: [
  { label: 'Vista general', path: '/wealth' },
  { label: 'Cuentas', path: '/wealth/accounts' },
] }

export const navigation = [
  { label: 'Resumen', path: '/dashboard', icon: LayoutDashboard, pages: [] },
  { label: 'Cartera', path: '/portfolio', icon: Wallet, pages: [
    { label: 'Activos', path: '/portfolio' },
    { label: 'Operaciones', path: '/transactions' },
    { label: 'Seguimiento', path: '/watchlist' },
  ] },
  wealthSection,
  { label: 'Rendimiento', path: '/analysis', icon: ChartNoAxesCombined, pages: [
    { label: 'Análisis', path: '/analysis' },
    { label: 'Evolución', path: '/evolution' },
    { label: 'Cotizaciones', path: '/market-status' },
  ] },
  { label: 'Planificación', path: '/planning', icon: Target, pages: [
    { label: 'Objetivos y rebalanceo', path: '/planning' },
    { label: 'Aportaciones', path: '/contributions' },
  ] },
]

export const addOperation = { label: 'Añadir operación', path: '/import', icon: FilePlus2 }
export const accountPages = [
  { label: 'Copias y exportación', path: '/backup', icon: Archive },
  { label: 'Seguridad de la cuenta', path: '/security', icon: ShieldCheck },
]

export function sectionFor(pathname: string) {
  const sectionPath = pathname.startsWith('/portfolio/') ? '/portfolio' : pathname
  return navigation.find(({ path, pages }) => path === sectionPath || pages.some(page => page.path === sectionPath))
}
