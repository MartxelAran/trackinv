import { useEffect, useId, useRef, useState } from 'react'
import { Search, X } from 'lucide-react'
import { Link } from 'react-router-dom'
import AssetAvatar from '../AssetAvatar'
import type { PortfolioPosition } from '../../types/portfolio'

const quantity = (value: number) => new Intl.NumberFormat('es-ES', { maximumFractionDigits: 8 }).format(value)
const money = (position: PortfolioPosition) => new Intl.NumberFormat('es-ES', { style: 'currency', currency: position.currency }).format(position.netInvested)
const normalize = (value: string) => value.normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLocaleLowerCase('es')

export default function DashboardPositions({ positions }: { positions: PortfolioPosition[] }) {
  const [open, setOpen] = useState(false)
  const [search, setSearch] = useState('')
  const [currency, setCurrency] = useState('')
  const dialog = useRef<HTMLDialogElement>(null)
  const trigger = useRef<HTMLButtonElement>(null)
  const titleId = useId()
  const currencies = [...new Set(positions.map(position => position.currency))].sort()
  const visible = positions.filter(position => (!currency || currency === position.currency) && normalize(`${position.assetName} ${position.platform}`).includes(normalize(search.trim())))

  useEffect(() => {
    if (!open) return
    const element = dialog.current
    const opener = trigger.current
    element?.showModal()
    return () => { element?.close(); opener?.focus({ preventScroll: true }) }
  }, [open])

  return <>
    <button ref={trigger} type="button" aria-label="Ver todas las posiciones" onClick={() => { setSearch(''); setCurrency(''); setOpen(true) }} className="text-[11px] font-semibold text-emerald-700">Ver todas</button>
    {open && <dialog ref={dialog} aria-labelledby={titleId} onCancel={event => { event.preventDefault(); setOpen(false) }} onKeyDown={event => { if (event.key === 'Escape') { event.preventDefault(); setOpen(false) } }} className="fixed inset-0 m-auto max-h-[85dvh] open:flex open:flex-col w-[calc(100%_-_2rem)] max-w-3xl overflow-hidden rounded-2xl border border-slate-200 bg-white p-0 text-slate-900 backdrop:bg-slate-950/40">
      <div className="flex shrink-0 items-start justify-between gap-4 border-b border-slate-100 p-4 sm:p-5">
        <div><p className="section-eyebrow">Tu inversión, activo a activo</p><h2 id={titleId} className="mt-1 text-lg font-semibold tracking-tight">Todas tus posiciones</h2><p className="mt-1 text-xs text-slate-500">Capital neto registrado; no es una valoración de mercado.</p></div>
        <button onClick={() => setOpen(false)} aria-label="Cerrar posiciones" className="rounded-lg p-2 text-slate-500 hover:bg-slate-100"><X size={18} /></button>
      </div>
      <div className="flex shrink-0 flex-wrap gap-2 border-b border-slate-100 p-4">
        <label className="relative min-w-0 flex-1"><span className="sr-only">Buscar posiciones</span><Search aria-hidden="true" size={16} className="pointer-events-none absolute left-3 top-3 text-slate-500" /><input autoFocus type="search" value={search} onChange={event => setSearch(event.target.value)} placeholder="Buscar activo o plataforma" className="min-h-10 w-full rounded-xl border border-slate-200 bg-slate-50 pl-9 pr-3 text-xs text-slate-900" /></label>
        {currencies.length > 1 && <label><span className="sr-only">Divisa de posiciones</span><select value={currency} onChange={event => setCurrency(event.target.value)} className="min-h-10 rounded-xl border border-slate-200 bg-slate-50 px-3 text-xs text-slate-700"><option value="">Todas las divisas</option>{currencies.map(value => <option key={value}>{value}</option>)}</select></label>}
      </div>
      <div className="min-h-0 max-h-[48dvh] flex-auto overflow-auto">
        {visible.length ? <>
          <div className="divide-y divide-slate-100 sm:hidden">{visible.map(position => <article key={position.assetId} className="p-4">
            <div className="flex items-center gap-3"><AssetAvatar name={position.assetName} /><div className="min-w-0"><Link to={`/portfolio?assetId=${position.assetId}`} onClick={() => setOpen(false)} className="block break-words text-sm font-semibold text-slate-800 hover:underline">{position.assetName}</Link><p className="mt-1 break-words text-xs text-slate-500">{position.platform} · {position.currency}</p></div></div>
            <dl className="mt-3 grid grid-cols-2 gap-3 rounded-xl bg-slate-50 p-3"><div><dt className="text-[10px] text-slate-500">{position.quantityComplete ? 'Unidades' : 'Unidades conocidas'}</dt><dd className="mt-1 break-all text-xs font-medium tabular-nums">{quantity(position.quantity)}</dd></div><div className="text-right"><dt className="text-[10px] text-slate-500">Capital neto</dt><dd className="mt-1 break-all text-sm font-semibold tabular-nums">{money(position)}</dd></div></dl>
            {position.estimatedAmountsIncluded && <p className="mt-2 text-[10px] text-amber-700">Incluye importes estimados</p>}
          </article>)}</div>
          <table className="hidden w-full text-left text-sm sm:table"><thead className="sticky top-0 z-10 bg-slate-50 text-xs text-slate-500"><tr><th className="px-5 py-3 font-medium">Activo / plataforma</th><th className="px-4 py-3 text-right font-medium">Unidades</th><th className="px-5 py-3 text-right font-medium">Capital neto</th></tr></thead><tbody className="divide-y divide-slate-100">{visible.map(position => <tr key={position.assetId} className="hover:bg-slate-50">
            <td className="px-5 py-4"><div className="flex items-center gap-3"><AssetAvatar name={position.assetName} /><div className="min-w-0"><Link to={`/portfolio?assetId=${position.assetId}`} onClick={() => setOpen(false)} className="font-medium text-slate-800 hover:underline">{position.assetName}</Link><p className="mt-1 text-xs text-slate-500">{position.platform} · {position.currency}</p></div></div></td>
            <td className="px-4 py-4 text-right tabular-nums">{quantity(position.quantity)}{!position.quantityComplete && <p className="mt-1 text-[10px] text-amber-700">Unidades conocidas</p>}</td>
            <td className="px-5 py-4 text-right tabular-nums"><span className="font-semibold">{money(position)}</span>{position.estimatedAmountsIncluded && <p className="mt-1 text-[10px] text-amber-700">Incluye importes estimados</p>}</td>
          </tr>)}</tbody></table>
        </> : <p role="status" className="p-6 text-sm text-slate-500">{positions.length ? 'No hay posiciones que coincidan con tu búsqueda.' : 'No hay posiciones abiertas.'}</p>}
      </div>
      <p className="shrink-0 border-t border-slate-100 px-4 py-3 text-xs text-slate-500">{visible.length} de {positions.length} posiciones abiertas. Las divisas se mantienen separadas.</p>
    </dialog>}
  </>
}
