export function wealthMoney(value: number | null, currency: string, compact = false) {
  return value === null ? 'Sin datos suficientes' : new Intl.NumberFormat('es-ES', {
    style: 'currency',
    currency,
    notation: compact ? 'compact' : 'standard',
  }).format(value)
}

export function wealthDate(value: string) {
  return new Intl.DateTimeFormat('es-ES', { day: 'numeric', month: 'short', year: 'numeric', timeZone: 'UTC' })
    .format(new Date(`${value}T00:00:00Z`))
}
