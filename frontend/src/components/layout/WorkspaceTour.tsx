import { useId, useLayoutEffect, useRef, useState } from 'react'
import { ArrowLeft, ArrowRight } from 'lucide-react'
import { useLocation, useNavigate } from 'react-router-dom'
import type { Location } from 'react-router-dom'
import { emptyTourSteps, portfolioTourSteps } from './tourSteps'

type Spotlight = { top: number; left: number; width: number; height: number }
export type TourOrigin = { location: Location; scrollX: number; scrollY: number }

export default function WorkspaceTour({ hasPortfolio, onDismiss }: {
  hasPortfolio: boolean
  onDismiss: (origin: TourOrigin | null) => void
}) {
  const [step, setStep] = useState(0)
  const [spotlight, setSpotlight] = useState<Spotlight | null>(null)
  const dialog = useRef<HTMLDialogElement>(null)
  const heading = useRef<HTMLHeadingElement>(null)
  const card = useRef<HTMLDivElement>(null)
  const origin = useRef<TourOrigin | null>(null)
  const headingId = useId()
  const descriptionId = useId()
  const location = useLocation()
  const navigate = useNavigate()
  const steps = hasPortfolio ? portfolioTourSteps : emptyTourSteps
  const current = steps[step] ?? steps[0]
  const isLast = step === steps.length - 1

  useLayoutEffect(() => {
    const element = dialog.current
    element?.showModal()
    return () => element?.close()
  }, [])

  useLayoutEffect(() => {
    heading.current?.focus({ preventScroll: true })
  }, [step])

  useLayoutEffect(() => {
    if (step === 0 || (current.path && current.path !== location.pathname)) return
    const workspace = document.querySelector('.workspace-main')
    if (!workspace) return
    const selector = current.target ? `[data-tour-target="${current.target}"]` : '[data-tour-target="page-heading"], h1'
    let frame = 0
    let target: Element | null = null
    let scrolledTarget: Element | null = null
    const resize = new ResizeObserver(schedule)
    if (card.current) resize.observe(card.current)

    function measure() {
      const next = workspace?.querySelector(selector) ?? workspace?.querySelector('h1') ?? null
      if (target !== next) {
        if (target) resize.unobserve(target)
        if (next) resize.observe(next)
        target = next
      }
      const bounds = target?.getBoundingClientRect()
      if (!bounds || !bounds.width || !bounds.height) {
        setSpotlight(null)
        return
      }
      const panel = card.current?.getBoundingClientRect()
      const visibleTargetBottom = bounds.top + Math.min(bounds.height, 120)
      if (target !== scrolledTarget && panel && window.innerWidth < 640 && visibleTargetBottom > panel.top) {
        const previousScroll = window.scrollY
        window.scrollBy({ top: visibleTargetBottom - panel.top, behavior: 'instant' })
        if (window.scrollY !== previousScroll) {
          scrolledTarget = target
          schedule()
          return
        }
      }
      const left = Math.max(4, bounds.left - 6)
      const top = Math.max(4, bounds.top - 6)
      const right = Math.min(window.innerWidth - 4, bounds.right + 6)
      const overlapsPanel = panel && right >= panel.left && left <= panel.right
      const bottom = Math.min(overlapsPanel ? panel.top - 4 : window.innerHeight - 4, bounds.bottom + 6)
      setSpotlight(right > left && bottom > top ? { left, top, width: right - left, height: bottom - top } : null)
    }

    function schedule() {
      cancelAnimationFrame(frame)
      frame = requestAnimationFrame(measure)
    }

    const mutation = new MutationObserver(schedule)
    mutation.observe(workspace, { childList: true, subtree: true })
    resize.observe(workspace)
    window.addEventListener('resize', schedule)
    window.addEventListener('scroll', schedule, true)
    schedule()
    return () => {
      cancelAnimationFrame(frame)
      mutation.disconnect()
      resize.disconnect()
      window.removeEventListener('resize', schedule)
      window.removeEventListener('scroll', schedule, true)
    }
  }, [current.path, current.target, location.pathname, step])

  function move(next: number) {
    origin.current ??= { location, scrollX: window.scrollX, scrollY: window.scrollY }
    const path = steps[next].path
    setSpotlight(null)
    setStep(next)
    if (next === 0) {
      const original = origin.current.location
      void navigate(original, { replace: true, state: original.state })
    } else if (path && (path !== location.pathname || location.search || location.hash)) {
      void navigate(path, { replace: true })
    }
    window.scrollTo({ top: 0, left: 0, behavior: 'instant' })
  }

  return (
    <dialog
      ref={dialog}
      aria-labelledby={headingId}
      aria-describedby={descriptionId}
      onCancel={event => {
        event.preventDefault()
        onDismiss(origin.current)
      }}
      className="workspace-tour fixed inset-0 m-0 h-dvh max-h-none w-full max-w-none overflow-hidden border-0 bg-transparent p-0 text-slate-900"
    >
      {spotlight ? (
        <div aria-hidden="true" className="fixed rounded-xl border-2 border-emerald-400 shadow-[0_0_0_200vmax_#020617a6]" style={spotlight} />
      ) : (
        <div aria-hidden="true" className="fixed inset-0 bg-slate-950/65" />
      )}
      <div ref={card} className={`fixed inset-x-3 bottom-[max(0.75rem,env(safe-area-inset-bottom))] flex max-h-[calc(100dvh-1.5rem)] flex-col rounded-2xl border border-slate-200 bg-white shadow-xl sm:right-6 sm:bottom-6 sm:left-auto sm:w-[25rem] ${step === 0 ? 'sm:top-1/2 sm:right-auto sm:bottom-auto sm:left-1/2 sm:-translate-x-1/2 sm:-translate-y-1/2' : ''}`}>
        <div className="min-h-0 overflow-y-auto overscroll-contain px-4 pt-4 pb-3 sm:px-5">
          <p className="text-xs font-medium text-emerald-700">Guía de Trackinv <span className="text-slate-500">· {step + 1} de {steps.length}</span></p>
          <h2 ref={heading} id={headingId} tabIndex={-1} className="mt-1.5 text-lg font-semibold leading-tight tracking-tight focus:outline-none">{current.title}</h2>
          <p id={descriptionId} className="mt-1.5 text-sm leading-5 text-slate-600">{current.description}</p>
        </div>
        <div className="flex shrink-0 items-center justify-between gap-2 border-t border-slate-200 px-3 py-2 sm:px-5">
          <button type="button" onClick={() => onDismiss(origin.current)} className="min-h-11 rounded-lg px-1 text-sm font-medium text-slate-600 hover:text-slate-900">
            {step === 0 ? 'Ahora no' : 'Salir'}
          </button>
          <div className="flex items-center gap-2">
            {step > 0 && <button type="button" onClick={() => move(step - 1)} className="secondary-action px-2.5">
              <ArrowLeft size={16} aria-hidden="true" className="hidden sm:block" />Atrás
            </button>}
            <button type="button" onClick={() => isLast ? onDismiss(origin.current) : move(step + 1)} className="primary-action px-2.5">
              {step === 0 ? 'Empezar' : isLast ? 'Finalizar' : 'Siguiente'}
              {!isLast && <ArrowRight size={16} aria-hidden="true" className="hidden sm:block" />}
            </button>
          </div>
        </div>
      </div>
    </dialog>
  )
}
