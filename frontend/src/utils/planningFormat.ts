export const money = (value: number | null, currency: string) => value === null ? 'No disponible' : new Intl.NumberFormat('es-ES', { style: 'currency', currency }).format(value)
export const number = (value: number | null) => value === null ? '—' : new Intl.NumberFormat('es-ES', { maximumFractionDigits: 2 }).format(value)
