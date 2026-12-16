import { useEffect, useId, useRef, useState } from 'react'
import type { FormEvent } from 'react'
import { X } from 'lucide-react'
import SymbolSearch from '../SymbolSearch'
import { getImportErrorMessage } from '../../services/importService'
import { updateAsset } from '../../services/portfolioService'
import type { Asset } from '../../types/portfolio'

export default function AssetReferenceDialog({ asset, onClose, onSaved }: {
  asset: Asset
  onClose: () => void
  onSaved: (asset: Asset) => void
}) {
  const titleId = useId()
  const referenceId = useId()
  const dialog = useRef<HTMLDialogElement>(null)
  const [marketSymbol, setMarketSymbol] = useState(asset.marketSymbol ?? '')
  const [savingSymbol, setSavingSymbol] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const saving = useRef(false)
  const title = asset.marketSymbol ? 'Cambiar referencia' : 'Configurar cotización'
  const symbolUnchanged = (marketSymbol.trim() || null) === (asset.marketSymbol ?? null)
  const goldAssetUsesAppleTicker = /gold|oro/i.test(asset.name) && marketSymbol.trim().toUpperCase() === 'AAPL'

  useEffect(() => {
    const element = dialog.current
    element?.showModal()
    return () => element?.close()
  }, [])

  async function saveMarketSymbol(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (saving.current || symbolUnchanged) return
    saving.current = true
    setSavingSymbol(true)
    setError(null)
    try {
      const updated = await updateAsset(asset.id, {
        name: asset.name, identifier: asset.identifier, assetType: asset.assetType,
        platform: asset.platform, currency: asset.currency, marketSymbol: marketSymbol.trim() || null,
      })
      onSaved(updated)
    } catch (requestError) {
      setError(getImportErrorMessage(requestError))
    } finally {
      saving.current = false
      setSavingSymbol(false)
    }
  }

  return (
    <dialog ref={dialog} aria-labelledby={titleId} onCancel={event => {
      event.preventDefault()
      if (!saving.current) onClose()
    }} className="fixed inset-0 m-auto max-h-[85dvh] w-[calc(100%_-_1.5rem)] max-w-2xl overflow-y-auto overscroll-contain rounded-2xl border border-slate-200 bg-white p-0 text-slate-900 backdrop:bg-slate-950/45">
      <div className="flex items-start justify-between gap-4 border-b border-slate-200 px-4 py-4 sm:px-6">
        <div className="min-w-0">
          <h2 id={titleId} className="text-lg font-semibold tracking-tight">{title}</h2>
          <p className="mt-1 break-words text-sm text-slate-500">{asset.name}</p>
        </div>
        <button type="button" onClick={onClose} disabled={savingSymbol} aria-label="Cerrar configuración"
          className="grid size-11 shrink-0 place-items-center rounded-lg text-slate-600 hover:bg-slate-100 disabled:opacity-50">
          <X size={19} aria-hidden="true" />
        </button>
      </div>
      <form className="space-y-4 p-4 sm:p-6" onSubmit={event => void saveMarketSymbol(event)}>
        <SymbolSearch disabled={savingSymbol} onSelect={result => setMarketSymbol(result.marketSymbol)} />
        <div className="grid gap-x-2 gap-y-1 sm:grid-cols-[minmax(0,1fr)_auto]">
          <label htmlFor={referenceId} className="text-xs font-medium text-slate-600 sm:col-start-1">Símbolo de mercado de Twelve Data</label>
          <input id={referenceId} aria-describedby={`${referenceId}-saved`} value={marketSymbol} disabled={savingSymbol} maxLength={100}
            onChange={event => setMarketSymbol(event.target.value)} placeholder="Ej.: VWCE:XETR o BTC/USD"
            className="min-h-11 w-full rounded-lg border border-slate-200 px-3 py-2 text-sm outline-none focus:border-emerald-500 focus:ring-2 focus:ring-emerald-100 sm:col-start-1" />
          <p id={`${referenceId}-saved`} className="break-words text-xs text-slate-500 sm:col-start-1">
            Referencia guardada para este activo: <strong className="font-semibold text-slate-700">{asset.marketSymbol || 'ninguna'}</strong>
          </p>
          <button type="submit" disabled={savingSymbol || symbolUnchanged}
            className="min-h-11 justify-self-end rounded-lg bg-emerald-600 px-4 py-2 text-sm font-semibold text-white hover:bg-emerald-700 disabled:opacity-50 sm:col-start-2 sm:row-start-2">
            {savingSymbol ? 'Comprobando y guardando…' : 'Guardar referencia'}
          </button>
        </div>
        {goldAssetUsesAppleTicker && <p role="alert" className="rounded-lg border border-amber-200 bg-amber-50 p-3 text-sm text-amber-900">AAPL corresponde a Apple, no al oro. Para una referencia de oro puedes usar, por ejemplo, GLD o IAU; comprueba que el símbolo esté disponible en Twelve Data antes de guardarlo.</p>}
        {error && <p role="alert" className="rounded-lg border border-red-200 bg-red-50 p-3 text-sm text-red-800">{error}</p>}
      </form>
    </dialog>
  )
}
