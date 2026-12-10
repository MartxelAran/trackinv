import { useId, useLayoutEffect, useRef, useState } from 'react'
import { ArrowLeft, ArrowRight, Compass } from 'lucide-react'
import { navigationGroups } from './navigation'

const stepCount = navigationGroups.length + 1

export default function WorkspaceTour({ onDismiss }: { onDismiss: () => void }) {
  const [step, setStep] = useState(0)
  const dialog = useRef<HTMLDialogElement>(null)
  const content = useRef<HTMLDivElement>(null)
  const heading = useRef<HTMLHeadingElement>(null)
  const headingId = useId()
  const group = navigationGroups[step - 1]
  const isLast = step === stepCount - 1

  useLayoutEffect(() => {
    const element = dialog.current
    element?.showModal()
    return () => element?.close()
  }, [])

  useLayoutEffect(() => {
    if (content.current) content.current.scrollTop = 0
    heading.current?.focus({ preventScroll: true })
  }, [step])

  return (
    <dialog
      ref={dialog}
      aria-labelledby={headingId}
      onCancel={event => {
        event.preventDefault()
        onDismiss()
      }}
      className="fixed inset-0 m-auto max-h-[calc(100dvh-2rem)] w-[calc(100%-2rem)] max-w-lg overflow-hidden rounded-3xl border border-slate-200 bg-white p-0 text-slate-900 backdrop:bg-slate-950/50"
    >
      <div className="flex max-h-[calc(100dvh-2rem-2px)] flex-col">
        <div ref={content} className="min-h-0 overflow-y-auto overscroll-contain px-5 pt-5 pb-4 sm:px-7 sm:pt-7">
          <div className="mb-4 flex items-center justify-between gap-3">
            <span className="inline-flex items-center gap-2 text-sm font-semibold text-emerald-700">
              <Compass size={18} aria-hidden="true" />
              Guía de Trackinv
            </span>
            <span className="text-xs font-medium text-slate-600">Paso {step + 1} de {stepCount}</span>
          </div>
          <h2 ref={heading} id={headingId} tabIndex={-1} className="text-2xl font-semibold tracking-tight focus:outline-none">
            {group?.title ?? 'Te damos la bienvenida'}
          </h2>
          {group ? (
            <ul className="mt-3 divide-y divide-slate-100">
              {group.items.map(({ path, label, icon: Icon, description }) => (
                <li key={path} className="flex items-start gap-3 py-2.5">
                  <span className="flex size-8 shrink-0 items-center justify-center rounded-lg bg-emerald-50 text-emerald-700">
                    <Icon size={16} aria-hidden="true" />
                  </span>
                  <div>
                    <p className="text-sm font-semibold">{label}</p>
                    <p className="mt-0.5 text-sm text-slate-600">{description}</p>
                  </div>
                </li>
              ))}
            </ul>
          ) : (
            <div className="mt-3 space-y-3 text-sm leading-relaxed text-slate-600">
              <p>Trackinv reúne las inversiones de tus distintos brókeres. Para empezar, registra o importa tus operaciones en <strong className="text-slate-800">Importar datos</strong>.</p>
              <p>El selector <strong className="text-slate-800">Cartera activa</strong>, en la cabecera, cambia la cartera que estás consultando. Abre el menú lateral, o <strong className="text-slate-800">Más</strong> en el móvil, para encontrar todas las secciones.</p>
              <p>En el menú de perfil puedes cambiar el tema y gestionar la seguridad de tu cuenta.</p>
            </div>
          )}
        </div>
        <div className="flex shrink-0 flex-wrap items-center justify-between gap-x-3 gap-y-2 border-t border-slate-200 px-4 py-3 sm:px-7">
          <button type="button" onClick={onDismiss} className="min-h-11 rounded-lg px-1 text-sm font-medium text-slate-600 hover:text-slate-900">
            Saltar guía
          </button>
          <div className="flex items-center gap-2">
            {step > 0 && (
              <button type="button" onClick={() => setStep(step - 1)} className="secondary-action px-2.5 sm:px-4">
                <ArrowLeft size={16} aria-hidden="true" className="hidden sm:block" />
                Atrás
              </button>
            )}
            <button type="button" onClick={isLast ? onDismiss : () => setStep(step + 1)} className="primary-action px-2.5 sm:px-4">
              {isLast ? 'Finalizar' : 'Siguiente'}
              {!isLast && <ArrowRight size={16} aria-hidden="true" className="hidden sm:block" />}
            </button>
          </div>
        </div>
      </div>
    </dialog>
  )
}
