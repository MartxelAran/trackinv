import { useRef, useState } from 'react'
import type { FormEvent } from 'react'
import { LoaderCircle, Plus, X } from 'lucide-react'
import { createAssetFromImport, getImportErrorMessage } from '../../services/importService'
import type { Asset, AssetType } from '../../types/portfolio'
import SymbolSearch from '../SymbolSearch'

const inputClass = 'mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2.5 text-sm focus:border-emerald-500 focus:outline-none focus:ring-2 focus:ring-emerald-100'

export default function ManualAssetForm({ onCreated, onCancel }: {
  onCreated: (asset: Asset) => void
  onCancel: () => void
}) {
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const pending = useRef(false)
  const [details, setDetails] = useState({ name: '', identifier: '', assetType: 'FUND' as AssetType, currency: 'EUR', marketSymbol: '' })

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (pending.current) return
    const form = new FormData(event.currentTarget)
    pending.current = true
    setBusy(true)
    setError(null)
    try {
      const asset = await createAssetFromImport({
        name: String(form.get('name')).trim(),
        identifier: String(form.get('identifier')).trim(),
        assetType: String(form.get('assetType')) as AssetType,
        platform: String(form.get('platform')).trim(),
        currency: String(form.get('currency')).trim().toUpperCase(),
        marketSymbol: details.marketSymbol.trim(),
      })
      onCreated(asset)
    } catch (requestError) {
      setError(getImportErrorMessage(requestError))
    } finally {
      pending.current = false
      setBusy(false)
    }
  }

  return (
    <section className="rounded-2xl border border-emerald-200 bg-emerald-50/40 p-5 sm:p-6" aria-labelledby="manual-asset-heading">
      <div className="mb-4 flex items-start justify-between gap-3">
        <div>
          <h3 id="manual-asset-heading" className="font-semibold text-slate-900">Crear un activo</h3>
          <p className="mt-1 text-sm text-slate-600">Se guardará en tu cartera y quedará seleccionado para la operación.</p>
        </div>
        <button type="button" onClick={onCancel} disabled={busy} aria-label="Cerrar creación de activo" className="rounded-lg p-2 text-slate-500 hover:bg-white disabled:opacity-40"><X size={18} /></button>
      </div>
      <form onSubmit={(event) => void submit(event)}>
        <fieldset disabled={busy} className="grid gap-4 sm:grid-cols-2 disabled:opacity-60">
          <div className="sm:col-span-2"><SymbolSearch disabled={busy} allowWithoutHistory onSelect={(result) => setDetails({
            name: result.name, identifier: result.symbol, assetType: result.suggestedAssetType,
            currency: /^[A-Z]{3}$/.test(result.currency) ? result.currency : '',
            marketSymbol: result.marketSymbol,
          })} /></div>
          <label className="text-sm font-medium text-slate-700 sm:col-span-2">Nombre del activo
            <input autoFocus name="name" value={details.name} onChange={(event) => setDetails((current) => ({ ...current, name: event.target.value }))} required maxLength={255} pattern=".*\S.*" placeholder="Ej. Fondo indexado global" className={inputClass} />
          </label>
          <label className="text-sm font-medium text-slate-700">Tipo de activo
            <select name="assetType" value={details.assetType} onChange={(event) => setDetails((current) => ({ ...current, assetType: event.target.value as AssetType }))} className={inputClass}>
              <option value="FUND">Fondo</option><option value="ETF">ETF</option><option value="STOCK">Acción</option><option value="CRYPTO">Criptoactivo</option><option value="OTHER">Otro</option>
            </select>
          </label>
          <label className="text-sm font-medium text-slate-700">Plataforma o broker
            <input name="platform" required maxLength={255} pattern=".*\S.*" placeholder="Ej. MyInvestor" className={inputClass} />
          </label>
          <label className="text-sm font-medium text-slate-700">ISIN, ticker o identificador <span className="font-normal text-slate-400">(opcional)</span>
            <input name="identifier" value={details.identifier} onChange={(event) => setDetails((current) => ({ ...current, identifier: event.target.value }))} maxLength={100} className={inputClass} />
          </label>
          <label className="text-sm font-medium text-slate-700">Divisa
            <input name="currency" value={details.currency} onChange={(event) => setDetails((current) => ({ ...current, currency: event.target.value }))} required minLength={3} maxLength={3} pattern="[A-Za-z]{3}" title="Código de divisa de tres letras, como EUR o USD" className={`${inputClass} uppercase`} />
          </label>
          <label className="text-sm font-medium text-slate-700 sm:col-span-2">Símbolo de mercado <span className="font-normal text-slate-400">(opcional)</span>
            <input name="marketSymbol" value={details.marketSymbol} onChange={(event) => setDetails((current) => ({ ...current, marketSymbol: event.target.value }))} maxLength={100} placeholder="Ej. XAU/EUR o AAPL:NASDAQ" className={inputClass} />
          </label>
          <p className="text-xs leading-relaxed text-slate-500 sm:col-span-2">Si tienes el mismo instrumento en otra plataforma, crea un activo independiente para esa plataforma.</p>
          {error && <p role="alert" className="rounded-lg bg-red-50 p-3 text-sm text-red-800 sm:col-span-2">{error}</p>}
          <div className="flex flex-wrap justify-end gap-3 sm:col-span-2">
            <button type="button" onClick={onCancel} className="rounded-lg border border-slate-300 px-4 py-2 text-sm font-medium text-slate-700">Cancelar</button>
            <button type="submit" className="inline-flex items-center gap-2 rounded-lg bg-slate-900 px-4 py-2 text-sm font-semibold text-white">
              {busy ? <LoaderCircle size={16} className="animate-spin" /> : <Plus size={16} />}{busy ? 'Creando…' : 'Crear y seleccionar activo'}
            </button>
          </div>
        </fieldset>
      </form>
    </section>
  )
}
