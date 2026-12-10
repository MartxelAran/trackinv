type TourStep = { title: string; description: string; path?: string; target?: string }

export const portfolioTourSteps: TourStep[] = [
  {
    title: 'Te damos la bienvenida',
    description: 'Recorre Trackinv para ver dónde se registran operaciones, se consultan inversiones y se planifican aportaciones. Puedes volver a abrir la guía desde el botón de ayuda.',
  },
  {
    title: 'Elige la cartera que quieres consultar',
    description: 'El selector cambia la cartera que estás viendo. Usa Nueva cartera si quieres llevar por separado inversiones con distintos objetivos.',
    path: '/dashboard',
    target: 'portfolio-switcher',
  },
  {
    title: 'Resumen de cartera',
    description: 'Aquí ves el capital neto registrado por divisa y tus movimientos recientes. Consulta Rendimiento para ver las valoraciones de mercado disponibles.',
    path: '/dashboard',
    target: 'dashboard-capital',
  },
  {
    title: 'Añade tus primeras operaciones',
    description: 'Elige un archivo compatible de MyInvestor, Inversis o Trade Republic, o usa Entrada manual. Puedes revisar los datos antes de guardarlos.',
    path: '/import',
    target: 'operation-sources',
  },
  {
    title: 'Activos de tu cartera',
    description: 'En Cartera puedes cambiar entre Activos, Operaciones y Seguimiento. Abre un activo para ver su detalle y configurar su referencia de mercado.',
    path: '/portfolio',
    target: 'section-views',
  },
  {
    title: 'Historial de operaciones',
    description: 'Consulta compras, ventas, dividendos y comisiones. Puedes revisar los cambios antes de corregir o eliminar un movimiento.',
    path: '/transactions',
  },
  {
    title: 'Lista de seguimiento',
    description: 'Guarda productos que quieres observar y abre su gráfico para consultar precios. Tus posiciones se calculan a partir de las operaciones registradas.',
    path: '/watchlist',
  },
  {
    title: 'Análisis de inversiones',
    description: 'En Rendimiento puedes consultar la distribución y las valoraciones estimadas por divisa. Los avisos indican qué datos faltan o dependen de una referencia de mercado.',
    path: '/analysis',
    target: 'section-views',
  },
  {
    title: 'Evolución en el tiempo',
    description: 'Elige una divisa y un intervalo para comparar el capital neto registrado con el valor estimado de las inversiones que conservas.',
    path: '/evolution',
  },
  {
    title: 'Estado de las cotizaciones',
    description: 'Comprueba la fecha de las cotizaciones y qué activos necesitan una referencia de mercado para poder valorarse.',
    path: '/market-status',
  },
  {
    title: 'Objetivos y rebalanceo',
    description: 'Fija un importe y una fecha objetivo. Puedes definir los pesos que buscas y consultar los ajustes orientativos por divisa.',
    path: '/planning',
    target: 'section-views',
  },
  {
    title: 'Aportaciones mensuales',
    description: 'Crea un plan mensual y marca cada aportación como completada vinculando una compra de tu historial.',
    path: '/contributions',
  },
  {
    title: 'Copias y exportación',
    description: 'Desde el menú de perfil puedes exportar tus datos a CSV o guardar una copia JSON. Al recuperarla se crea una cartera independiente.',
    path: '/backup',
  },
  {
    title: 'Seguridad de la cuenta',
    description: 'Abre el menú de perfil para acceder a Seguridad. Aquí puedes verificar el estado del correo y activar la verificación en dos pasos.',
    path: '/security',
  },
]

export const emptyTourSteps: TourStep[] = [
  portfolioTourSteps[0],
  {
    title: 'Crea tu primera cartera',
    description: 'Usa Nueva cartera para empezar. Cuando tengas una cartera activa, vuelve a abrir la guía desde el botón de ayuda para recorrer todas las secciones.',
    target: 'portfolio-switcher',
  },
]
