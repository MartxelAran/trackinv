import { createContext, useContext } from 'react'

export type ThemeMode = 'system' | 'light' | 'dark'
export type Theme = { mode: ThemeMode; resolved: 'light' | 'dark'; setMode: (mode: ThemeMode) => void }
export const ThemeContext = createContext<Theme | null>(null)
export function useTheme() {
  const context = useContext(ThemeContext)
  if (!context) throw new Error('ThemeProvider is required')
  return context
}
