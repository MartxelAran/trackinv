import { useEffect, useId, useRef, useState } from 'react'
import { LoaderCircle } from 'lucide-react'
import type { Portfolio } from '../../types/workspace'
import { getImportErrorMessage } from '../../services/importService'

export default function PortfolioDeleteDialog({ portfolio, onCancel, onDelete }: {
  portfolio: Portfolio
  onCancel: () => void
  onDelete: (id: number) => Promise<void>
}) {
  const dialog = useRef<HTMLDialogElement>(null)
  const pending = useRef(false)
  const titleId = useId()
  const descriptionId = useId()
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    const element = dialog.current
    element?.showModal()
    return () => element?.close()
  }, [])

  async function confirm() {
    if (pending.current) return
    pending.current = true
    setBusy(true)
    setError(null)
    try {
      await onDelete(portfolio.id)
    } catch (requestError) {
      setError(getImportErrorMessage(requestError))
    } finally {
      pending.current = false
      setBusy(false)
    }
  }

  return (
    <dialog ref={dialog} aria-labelledby={titleId} aria-describedby={descriptionId}
      onCancel={event => {
        event.preventDefault()
        if (!pending.current) onCancel()
      }}
      className="fixed inset-0 m-auto max-h-[85dvh] w-[calc(100%_-_1.5rem)] max-w-md overflow-y-auto rounded-2xl border border-slate-200 bg-white p-5 text-slate-900 backdrop:bg-slate-950/45 sm:p-6">
      <h2 id={titleId} className="break-words text-lg font-semibold">Eliminar «{portfolio.name}»</h2>
      <p id={descriptionId} className="mt-2 text-sm leading-6 text-slate-600">
        Se borrarán sus activos, operaciones, objetivos, planes de aportación y productos en seguimiento. El borrado es definitivo.
      </p>
      {error && <p role="alert" className="mt-3 rounded-lg bg-red-50 p-3 text-sm text-red-800">{error}</p>}
      <div className="mt-5 flex flex-wrap justify-end gap-2">
        <button type="button" className="secondary-action" onClick={onCancel} disabled={busy}>Cancelar</button>
        <button type="button" onClick={() => void confirm()} disabled={busy}
          className="inline-flex min-h-11 items-center gap-2 rounded-xl bg-red-700 px-4 py-2 text-sm font-semibold text-white hover:bg-red-800 disabled:opacity-50">
          {busy && <LoaderCircle size={16} aria-hidden="true" className="animate-spin" />}
          {busy ? 'Eliminando…' : 'Eliminar cartera'}
        </button>
      </div>
    </dialog>
  )
}
