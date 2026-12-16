import { useEffect, useId, useRef, useState } from 'react'
import { ArrowRight, Bell, CalendarClock, X } from 'lucide-react'
import { Link, useLocation } from 'react-router-dom'
import { getContributionReminder } from '../../services/contributionService'
import type { ContributionReminder as Reminder } from '../../types/contributions'

export default function ContributionReminder() {
  const [data, setData] = useState<Reminder>()
  const location = useLocation()
  const [open, setOpen] = useState(false)
  const [failed, setFailed] = useState(false)
  const panelId = useId()
  const trigger = useRef<HTMLButtonElement>(null)
  const root = useRef<HTMLDivElement>(null)

  useEffect(() => {
    if (!open) return
    function outside(event: Event) {
      if (event.target instanceof Node && !root.current?.contains(event.target)) setOpen(false)
    }
    function escape(event: KeyboardEvent) {
      if (event.key === 'Escape') {
        setOpen(false)
        trigger.current?.focus()
      }
    }
    document.addEventListener('pointerdown', outside)
    document.addEventListener('focusin', outside)
    document.addEventListener('keydown', escape)
    return () => {
      document.removeEventListener('pointerdown', outside)
      document.removeEventListener('focusin', outside)
      document.removeEventListener('keydown', escape)
    }
  }, [open])

  useEffect(() => {
    let request: AbortController | undefined
    function refresh() {
      request?.abort()
      const { signal } = request = new AbortController()
      getContributionReminder(signal).then(result => {
        if (!signal.aborted) {
          setData(result)
          setFailed(false)
        }
      }).catch(() => { if (!signal.aborted) setFailed(true) })
    }
    refresh()
    // Check the date locally so an idle tab does not continually renew the session.
    let day = new Date().toDateString()
    const timer = window.setInterval(() => {
      const current = new Date().toDateString()
      if (day !== current) {
        day = current
        refresh()
      }
    }, 60000)
    window.addEventListener('focus', refresh)
    window.addEventListener('contributions-changed', refresh)
    return () => {
      request?.abort()
      window.clearInterval(timer)
      window.removeEventListener('focus', refresh)
      window.removeEventListener('contributions-changed', refresh)
    }
  }, [location.key])
  const count = data?.count ?? 0
  const summary = count === 1 ? '1 aportación por confirmar' : count + ' aportaciones por confirmar'
  const due = data?.oldestDueDate
  const date = due && new Intl.DateTimeFormat('es-ES', { dateStyle: 'medium', timeZone: 'UTC' })
    .format(new Date(due + 'T00:00:00Z'))

  return (
    <div ref={root} className="relative">
      <button ref={trigger} type="button" aria-expanded={open} aria-controls={open ? panelId : undefined}
        aria-label={count ? 'Notificaciones, ' + summary : 'Notificaciones'} title="Notificaciones"
        onClick={() => {
          if (!open) window.dispatchEvent(new Event('contributions-changed'))
          setOpen(!open)
        }}
        className="relative grid size-11 place-items-center rounded-xl text-slate-600 hover:bg-slate-50 hover:text-emerald-700 aria-expanded:bg-slate-100">
        <Bell size={21} aria-hidden="true" />
        {count > 0 && <span aria-hidden="true" className="absolute right-0 top-0 grid h-[18px] min-w-[18px] place-items-center rounded-full bg-red-700 px-1 text-[10px] font-bold leading-none text-white ring-2 ring-[var(--app-surface)]">
          {count > 99 ? '99+' : count}
        </span>}
      </button>
      {open && <section id={panelId} aria-label="Notificaciones" className="absolute right-0 top-full z-50 mt-2 max-h-[calc(100dvh_-_6rem)] w-[min(22rem,calc(100vw_-_2rem))] overflow-y-auto rounded-2xl border border-slate-200 bg-white text-sm text-slate-900 shadow-xl">
        <div className="flex items-center justify-between border-b border-slate-100 py-2 pl-4 pr-2">
          <h2 className="font-semibold">Notificaciones</h2>
          <button type="button" aria-label="Cerrar notificaciones" className="grid size-9 place-items-center rounded-lg text-slate-500 hover:bg-slate-100"
            onClick={() => { setOpen(false); trigger.current?.focus() }}><X size={17} aria-hidden="true" /></button>
        </div>
        <div role="status">
          {failed ? <p className="p-4 text-red-700">No se han podido actualizar los avisos. <button className="underline" onClick={() => window.dispatchEvent(new Event('contributions-changed'))}>Reintentar</button></p>
            : !data ? <p className="p-4 text-slate-600">Cargando avisos…</p>
            : !due ? <p className="p-4 text-slate-600">Estás al día. No tienes aportaciones por confirmar.</p>
            : <Link to={'/contributions?month=' + due.slice(0, 7)} onClick={() => setOpen(false)}
                className="flex items-start gap-3 p-4 hover:bg-slate-50 focus-visible:-outline-offset-4">
                <span className="grid size-10 shrink-0 place-items-center rounded-xl bg-amber-100 text-amber-800">
                  <CalendarClock size={20} aria-hidden="true" />
                </span>
                <div className="min-w-0">
                  <p className="font-semibold">{summary}</p>
                  <p className="mt-1 text-xs leading-5 text-slate-600 [overflow-wrap:anywhere]">
                    {count > 1 && 'La más antigua es '}{data.name} · <time dateTime={due}>{date}</time>
                  </p>
                  <span className="mt-3 inline-flex items-center gap-1.5 text-sm font-semibold text-emerald-700">Revisar aportaciones <ArrowRight size={15} aria-hidden="true" /></span>
                </div>
              </Link>}
        </div>
      </section>}
    </div>
  )
}
