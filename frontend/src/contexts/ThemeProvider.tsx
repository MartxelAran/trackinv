import { useEffect, useState, useSyncExternalStore } from 'react'
import type { ReactNode } from 'react'
import { ThemeContext } from './ThemeContext'
import type { ThemeMode } from './ThemeContext'

const STORAGE_KEY = 'trackinv.theme'
function readMode(): ThemeMode {
  try {
    const stored = localStorage.getItem(STORAGE_KEY)
    return stored === 'light' || stored === 'dark' ? stored : 'system'
  } catch { return 'system' }
}
function subscribeSystem(onChange: () => void) {
  const media = window.matchMedia('(prefers-color-scheme: dark)')
  media.addEventListener('change', onChange)
  return () => media.removeEventListener('change', onChange)
}
const systemIsDark = () => window.matchMedia('(prefers-color-scheme: dark)').matches

export default function ThemeProvider({ children }: { children: ReactNode }) {
  const [mode, setPreference] = useState<ThemeMode>(readMode)
  const darkSystem = useSyncExternalStore(subscribeSystem, systemIsDark, () => false)
  const resolved = mode === 'system' ? darkSystem ? 'dark' : 'light' : mode
  useEffect(() => { document.documentElement.dataset.theme = resolved }, [resolved])
  useEffect(() => {
    function sync(event: StorageEvent) {
      if (event.key === STORAGE_KEY || event.key === null) setPreference(readMode())
    }
    window.addEventListener('storage', sync)
    return () => window.removeEventListener('storage', sync)
  }, [])
  function setMode(next: ThemeMode) {
    setPreference(next)
    document.documentElement.dataset.theme = next === 'system' ? systemIsDark() ? 'dark' : 'light' : next
    try { localStorage.setItem(STORAGE_KEY, next) } catch { /* The selected mode still works for this visit. */ }
  }
  return <ThemeContext.Provider value={{ mode, resolved, setMode }}>{children}</ThemeContext.Provider>
}
