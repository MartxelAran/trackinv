import { Monitor, Moon, Sun } from 'lucide-react'
import { useTheme } from '../../contexts/ThemeContext'
import type { ThemeMode } from '../../contexts/ThemeContext'

const options: { value: ThemeMode; label: string; icon: typeof Sun }[] = [
  { value: 'system', label: 'Sistema', icon: Monitor },
  { value: 'light', label: 'Claro', icon: Sun },
  { value: 'dark', label: 'Oscuro', icon: Moon },
]
export default function ThemeSelector() {
  const { mode, setMode } = useTheme()
  return <div role="group" aria-label="Apariencia" className="border-b border-slate-100 px-2 py-3"
    onKeyDown={event => {
      if (event.key !== 'ArrowLeft' && event.key !== 'ArrowRight') return
      event.preventDefault(); event.stopPropagation()
      const buttons = [...event.currentTarget.querySelectorAll<HTMLButtonElement>('button')]
      const index = buttons.indexOf(document.activeElement as HTMLButtonElement)
      buttons[(index + (event.key === 'ArrowRight' ? 1 : -1) + buttons.length) % buttons.length]?.focus()
    }}>
    <p className="mb-2 px-1 text-[10px] font-medium text-slate-500">Apariencia</p>
    <div className="grid grid-cols-3 gap-1 rounded-xl bg-slate-50 p-1">{options.map(({ value, label, icon: Icon }) => <button key={value} type="button" role="menuitemradio" aria-label={`Tema ${label}`} aria-checked={mode === value} tabIndex={-1} onClick={() => setMode(value)} className={`flex min-h-14 flex-col items-center justify-center gap-1 rounded-lg text-[10px] font-medium ${mode === value ? 'bg-white text-emerald-700 shadow-sm' : 'text-slate-500 hover:bg-slate-100'}`}><Icon size={16} strokeWidth={1.7} />{label}</button>)}</div>
  </div>
}
