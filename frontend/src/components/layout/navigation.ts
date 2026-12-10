import { Activity, ArrowLeftRight, CalendarDays, ChartNoAxesCombined, FileUp, LayoutDashboard, Target, Wallet, Star, Archive, ChartLine } from 'lucide-react'
export const navigationGroups = [
  { title: 'Mi patrimonio', items: [
    { label: 'Resumen', path: '/dashboard', icon: LayoutDashboard, description: 'Consulta el capital invertido, tus posiciones y los últimos movimientos.' },
    { label: 'Mi cartera', path: '/portfolio', icon: Wallet, description: 'Revisa tus activos por plataforma y configura sus referencias de mercado.' },
    { label: 'Transacciones', path: '/transactions', icon: ArrowLeftRight, description: 'Consulta, corrige o elimina compras, ventas, dividendos y comisiones.' },
    { label: 'Análisis', path: '/analysis', icon: ChartNoAxesCombined, description: 'Consulta el rendimiento estimado y la distribución por tipo de activo y plataforma.' },
    { label: 'Evolución', path: '/evolution', icon: ChartLine, description: 'Compara el capital neto invertido con el valor estimado de la cartera a lo largo del tiempo.' },
  ] },
  { title: 'Planificación', items: [
    { label: 'Objetivos y rebalanceo', path: '/planning', icon: Target, description: 'Fija una meta de ahorro y compara la distribución actual con la que quieres alcanzar.' },
    { label: 'Aportaciones', path: '/contributions', icon: CalendarDays, description: 'Planifica aportaciones mensuales y márcalas como completadas al vincular una compra registrada.' },
  ] },
  { title: 'Herramientas', items: [
    { label: 'Cotizaciones', path: '/market-status', icon: Activity, description: 'Comprueba la fecha y el estado de las referencias de mercado de tus activos.' },
    { label: 'Importar datos', path: '/import', icon: FileUp, description: 'Registra operaciones manualmente o revisa archivos compatibles de MyInvestor, Inversis o Trade Republic antes de importarlos.' },
    { label: 'Seguimiento', path: '/watchlist', icon: Star, description: 'Guarda instrumentos que te interesan y consulta su histórico.' },
    { label: 'Copias y exportación', path: '/backup', icon: Archive, description: 'Exporta tus datos en CSV o guarda una copia JSON que puedes recuperar en otra cartera.' },
  ] },
]
