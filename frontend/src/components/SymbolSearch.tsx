import { useEffect, useId, useRef, useState } from 'react'
import { ArrowDownLeft, LoaderCircle, Search } from 'lucide-react'
import { checkMarketReference, searchMarketSymbols } from '../services/portfolioService'
import { getImportErrorMessage } from '../services/importService'
import type { MarketSymbol } from '../types/portfolio'

export default function SymbolSearch({ onSelect, disabled = false, allowWithoutHistory = false }: {
  onSelect: (symbol: MarketSymbol) => void
  disabled?: boolean
  allowWithoutHistory?: boolean
}) {
  const id = useId()
  const [query, setQuery] = useState('')
  const [results, setResults] = useState<MarketSymbol[]>([])
  const [phase, setPhase] = useState<'idle' | 'loading' | 'done' | 'checking'>('idle')
  const [error, setError] = useState<string | null>(null)
  const [selected, setSelected] = useState<string | null>(null)
  const controller = useRef<AbortController | null>(null)
  const [unavailable, setUnavailable] = useState<MarketSymbol | null>(null)
  const [warnings, setWarnings] = useState<string[]>([])
  const disabledRef = useRef(disabled)
  useEffect(() => { disabledRef.current = disabled }, [disabled])

  useEffect(() => () => controller.current?.abort(), [])

  async function search() {
    if (!query.trim() || disabled || phase === 'loading' || phase === 'checking') return
    controller.current?.abort()
    const request = new AbortController()
    controller.current = request
    setPhase('loading')
    setError(null)
    setSelected(null)
    setUnavailable(null)
    setWarnings([])
    setResults([])
    try {
      const matches = await searchMarketSymbols(query.trim(), request.signal)
      if (!request.signal.aborted) { setResults(matches); setPhase('done') }
    } catch (requestError) {
      if (!request.signal.aborted) { setError(getImportErrorMessage(requestError)); setPhase('idle') }
    }
  }

  async function select(result: MarketSymbol) {
    controller.current?.abort()
    const request = new AbortController()
    controller.current = request
    setPhase('checking'); setError(null); setSelected(null); setUnavailable(null); setWarnings([])
    try {
      const checked = await checkMarketReference(result.marketSymbol, /^[A-Z]{3}$/.test(result.currency) ? result.currency : 'EUR', request.signal)
      if (request.signal.aborted || disabledRef.current) return
      onSelect({ ...result, marketSymbol: checked.marketSymbol })
      setSelected(`${result.name} · ${checked.marketSymbol}. Histórico comprobado (${checked.currency}, última cotización: ${checked.latestDate})`)
      setWarnings(checked.warnings)
      setResults([])
    } catch (requestError) {
      if (!request.signal.aborted && !disabledRef.current) {
        setError(`${result.name}: ${getImportErrorMessage(requestError)}`)
        setUnavailable(result)
      }
    } finally { if (!request.signal.aborted) setPhase('done') }
  }

  return (
    <section className="rounded-xl border border-slate-200 bg-slate-50 p-4" aria-label="Buscador de símbolos">
      <label htmlFor={id} className="block text-sm font-semibold text-slate-800">Buscar en Twelve Data</label>
      <p id={`${id}-hint`} className="mt-1 text-xs leading-relaxed text-slate-500">Busca por nombre o símbolo. Al seleccionar un resultado comprobaremos si tu clave permite consultar su histórico.</p>
      <div className="mt-3 flex flex-wrap gap-2">
        <input id={id} type="search" value={query} maxLength={100} disabled={disabled} aria-describedby={`${id}-hint`}
          onChange={(event) => { controller.current?.abort(); setQuery(event.target.value); setPhase('idle'); setResults([]); setError(null); setSelected(null); setUnavailable(null); setWarnings([]) }}
          onKeyDown={(event) => { if (event.key === 'Enter') { event.preventDefault(); void search() } }}
          placeholder="Ej. Apple, XAU/EUR o VWCE" className="min-w-0 flex-1 basis-48 rounded-lg border border-slate-300 bg-white px-3 py-2.5 text-sm focus:border-emerald-500 focus:outline-none focus:ring-2 focus:ring-emerald-100" />
        <button type="button" disabled={disabled || phase === 'loading' || phase === 'checking' || !query.trim()} onClick={() => void search()}
          className="inline-flex items-center justify-center gap-2 rounded-lg bg-slate-900 px-4 py-2.5 text-sm font-semibold text-white hover:bg-slate-800 disabled:cursor-not-allowed disabled:opacity-40">
          {phase === 'loading' ? <LoaderCircle size={16} className="animate-spin" /> : <Search size={16} />}{phase === 'loading' ? 'Buscando…' : 'Buscar'}
        </button>
      </div>
      <div aria-live="polite" className="text-xs">
        {phase === 'loading' && <p className="mt-3 text-slate-500">Consultando símbolos…</p>}
        {phase === 'checking' && <p className="mt-3 flex items-center gap-2 text-slate-500"><LoaderCircle size={14} className="animate-spin" /> Comprobando acceso al histórico…</p>}
        {phase === 'done' && !selected && <p className="mt-3 text-slate-500">{results.length ? `${results.length} ${results.length === 1 ? 'resultado' : 'resultados'}. Selecciona el instrumento y mercado que corresponda.` : 'No se han encontrado resultados. Prueba otro nombre o introduce el símbolo manualmente.'}</p>}
        {selected && <p className="mt-3 font-medium text-emerald-700">Seleccionado: {selected}. Revisa los datos antes de guardar.</p>}
      </div>
      {error && <p role="alert" className="mt-3 rounded-lg border border-red-200 bg-red-50 p-3 text-sm text-red-800">{error}</p>}
      {allowWithoutHistory && unavailable && <button type="button" disabled={disabled || phase === 'checking'}
        onClick={() => { onSelect({ ...unavailable, marketSymbol: '' }); setSelected(`${unavailable.name} · sin referencia de mercado`); setResults([]); setUnavailable(null); setError(null); setPhase('idle') }}
        className="mt-3 rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm font-medium text-slate-700">Usar datos del activo sin histórico</button>}
      {warnings.map((warning) => <p key={warning} className="mt-3 text-xs text-amber-800">{warning}</p>)}
      {results.length > 0 && <ul className="mt-3 max-h-72 overflow-y-auto rounded-lg border border-slate-200 bg-white">
        {results.map((result, index) => <li key={`${result.marketSymbol}:${result.micCode}:${result.currency}:${index}`} className="border-b border-slate-100 last:border-0">
          <button type="button" disabled={disabled || phase === 'checking'} onClick={() => void select(result)}
            className="flex w-full items-center justify-between gap-3 p-3 text-left hover:bg-emerald-50 focus-visible:outline-2 focus-visible:outline-emerald-500">
            <span className="min-w-0"><span className="block break-words text-sm font-semibold text-slate-800">{result.name}</span>
              <span className="mt-1 block break-words text-xs text-slate-500">{[result.symbol, result.exchange, result.micCode, result.currency, result.instrumentType, result.country].filter(Boolean).join(' · ')}</span></span>
            <ArrowDownLeft size={17} className="shrink-0 text-emerald-600" />
          </button>
        </li>)}
      </ul>}
      <p className="mt-3 text-xs leading-relaxed text-slate-500">La disponibilidad de cotizaciones depende de tu plan. Puedes crear el activo sin elegir una referencia de mercado.</p>
    </section>
  )
}
