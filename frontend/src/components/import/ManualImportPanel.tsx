import CalendarField from '../CalendarField'
import { useEffect, useRef, useState } from 'react'
import type { FormEvent } from 'react'
import { Link } from 'react-router-dom'
import { AlertCircle, ArrowLeft, ArrowRight, Check, CheckCircle2, LoaderCircle, Plus, ShieldCheck } from 'lucide-react'
import { createTransaction, getAssets, previewTransaction } from '../../services/portfolioService'
import { getImportErrorMessage } from '../../services/importService'
import type { Asset, InvestmentTransaction, InvestmentTransactionType, TransactionPreview, TransactionRequest } from '../../types/portfolio'
import ManualAssetForm from './ManualAssetForm'

const inputClass = 'mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2.5 text-sm focus:border-emerald-500 focus:outline-none focus:ring-2 focus:ring-emerald-100'
const operationTypes: { value: InvestmentTransactionType; label: string; description: string }[] = [
  { value: 'BUY', label: 'Compra', description: 'Añadir unidades' },
  { value: 'SELL', label: 'Venta', description: 'Vender unidades' },
  { value: 'DIVIDEND', label: 'Dividendo', description: 'Registrar un ingreso' },
  { value: 'FEE', label: 'Comisión', description: 'Registrar un gasto' },
]

function today() {
  const now = new Date()
  return `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}`
}

function emptyForm() {
  return { assetId: '', type: 'BUY' as InvestmentTransactionType, purchaseMode: 'UNITS' as 'UNITS' | 'AMOUNT', date: today(), time: '00:00', quantity: '', unitPrice: '', amount: '', fees: '', taxes: '', notes: '' }
}

// Normalize decimal separators without converting financial input to floating point.
function decimal(value: string) { return value.trim().replace(',', '.') || null }

function amountLabel(type: InvestmentTransactionType) {
  return type === 'BUY' ? 'Total a pagar' : type === 'FEE' ? 'Comisión pagada' : 'Importe neto recibido'
}

function formatMoney(value: string, currency: string) {
  const [whole, fraction = ''] = value.split('.')
  return `${new Intl.NumberFormat('es-ES').format(BigInt(whole))},${fraction.padEnd(2, '0')} ${currency}`
}

function manualError(error: unknown) {
  const message = getImportErrorMessage(error)
  if (message.startsWith('A sale cannot exceed')) return 'La venta supera las unidades disponibles en esa fecha y hora. Revisa la cantidad o registra primero las compras anteriores.'
  if (message.includes('historical trade quantities are missing')) return 'Faltan cantidades en operaciones anteriores. Completa esos datos antes de registrar una venta.'
  if (message.includes('dividend amount must be greater')) return 'El dividendo bruto debe ser mayor que la suma de comisiones e impuestos.'
  if (message.includes('fees and taxes must be less')) return 'El importe debe ser positivo y, en una venta, superar las comisiones e impuestos.'
  if (message.includes('Total spent must exceed')) return 'El dinero gastado debe superar la suma de comisiones e impuestos.'
  if (message.includes('Calculated quantity is outside')) return 'Las unidades calculadas quedan fuera de la precisión admitida. Comprueba el precio o introduce las unidades de tu justificante.'
  if (message.includes('Total spent cannot be represented')) return 'Con ese precio, ocho decimales no permiten representar el importe pagado con precisión. Introduce las unidades ejecutadas de tu justificante.'
  return message
}

export default function ManualImportPanel({ active }: { active: boolean }) {
  const [assets, setAssets] = useState<Asset[]>([])
  const [loading, setLoading] = useState(true)
  const [loadError, setLoadError] = useState<string | null>(null)
  const [reload, setReload] = useState(0)
  const [form, setForm] = useState(emptyForm)
  const [creatingAsset, setCreatingAsset] = useState(false)
  const [assetNotice, setAssetNotice] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [review, setReview] = useState<{ request: TransactionRequest; result: TransactionPreview } | null>(null)
  const [saved, setSaved] = useState<(Omit<InvestmentTransaction, 'totalAmount'> & { totalAmount: string }) | null>(null)
  const pending = useRef(false)
  const statusHeading = useRef<HTMLHeadingElement>(null)

  useEffect(() => {
    if (!active) return
    let cancelled = false
    getAssets().then((result) => { if (!cancelled) { setAssets(result); setLoadError(null) } })
      .catch((requestError: unknown) => { if (!cancelled) setLoadError(getImportErrorMessage(requestError)) })
      .finally(() => { if (!cancelled) setLoading(false) })
    return () => { cancelled = true }
  }, [reload, active])

  useEffect(() => {
    if (active) statusHeading.current?.focus()
  }, [active, review, saved])

  const asset = assets.find((item) => String(item.id) === form.assetId)
  const isTrade = form.type === 'BUY' || form.type === 'SELL'
  const byAmount = form.type === 'BUY' && form.purchaseMode === 'AMOUNT'
  const isFee = form.type === 'FEE'
  const typeLabel = operationTypes.find((item) => item.value === form.type)?.label

  function change<K extends keyof typeof form>(key: K, value: (typeof form)[K]) {
    setForm((current) => ({ ...current, [key]: value }))
    setError(null)
    setSaved(null)
  }

  async function prepare(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!asset || pending.current) return
    const request: TransactionRequest = {
      assetId: asset.id, type: form.type, date: form.date, time: form.time,
      quantity: isTrade && !byAmount ? decimal(form.quantity) : null,
      unitPrice: isTrade ? decimal(form.unitPrice) : null,
      amount: isTrade && !byAmount ? null : decimal(form.amount),
      fees: isFee ? null : decimal(form.fees),
      taxes: isFee ? null : decimal(form.taxes),
      notes: form.notes.trim() || null,
    }
    pending.current = true
    setBusy(true)
    setError(null)
    setAssetNotice(null)
    try {
      const result = await previewTransaction(request)
      setReview({ request, result })
    } catch (requestError) {
      setError(manualError(requestError))
    } finally {
      pending.current = false
      setBusy(false)
    }
  }

  async function confirm() {
    if (!review || pending.current) return
    pending.current = true
    setBusy(true)
    setError(null)
    try {
      const result = await createTransaction(review.request)
      setSaved({ ...result, totalAmount: review.result.totalAmount })
      setReview(null)
    } catch (requestError) {
      setError(manualError(requestError))
    } finally {
      pending.current = false
      setBusy(false)
    }
  }

  function registerAnother() {
    setForm({ ...emptyForm(), assetId: form.assetId, type: form.type, purchaseMode: form.purchaseMode, date: form.date, time: form.time })
    setSaved(null)
    setError(null)
  }

  if (loading) return <p role="status" className="flex items-center gap-2 p-6 text-sm text-slate-500"><LoaderCircle size={18} className="animate-spin" /> Cargando tus activos…</p>
  if (loadError) return (
    <div role="alert" className="rounded-xl border border-red-200 bg-red-50 p-5 text-sm text-red-800">
      <p>No se han podido cargar los activos. {loadError}</p>
      <button type="button" onClick={() => { setLoadError(null); setLoading(true); setReload((value) => value + 1) }} className="mt-3 font-semibold underline">Volver a intentar</button>
    </div>
  )

  return (
    <div className="grid items-start gap-6 xl:grid-cols-[minmax(0,1fr)_280px]">
      <div className="min-w-0 space-y-5">
        {error && <div role="alert" className="flex items-start gap-3 rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-800"><AlertCircle size={18} className="mt-0.5 shrink-0" /><span>{error}</span></div>}
        {assetNotice && <p role="status" className="rounded-xl border border-emerald-200 bg-emerald-50 p-4 text-sm text-emerald-800">{assetNotice}</p>}

        {saved ? (
          <section className="rounded-2xl border border-emerald-200 bg-white p-6 sm:p-8">
            <CheckCircle2 size={36} className="mb-4 text-emerald-600" />
            <h3 ref={statusHeading} tabIndex={-1} className="text-xl font-semibold text-slate-900">Operación registrada</h3>
            <p className="mt-2 text-sm text-slate-600">{typeLabel} de {saved.assetName}, del {saved.date.split('-').reverse().join('/')} a las {saved.time.slice(0, 5)}.</p>
            <p className="mt-5 text-sm text-slate-500">{amountLabel(saved.type)}</p>
            <p className="mt-1 text-3xl font-semibold tabular-nums text-slate-900">{formatMoney(saved.totalAmount, asset?.currency ?? '')}</p>
            <p className="mt-2 text-xs text-slate-500">Referencia #{saved.id} · Ya disponible en tu historial y en el resumen de cartera.</p>
            <div className="mt-6 flex flex-wrap gap-3">
              <button type="button" onClick={registerAnother} className="rounded-lg bg-emerald-600 px-4 py-2.5 text-sm font-semibold text-white hover:bg-emerald-700">Registrar otra operación</button>
              <Link to="/transactions" className="inline-flex items-center gap-2 rounded-lg border border-slate-300 px-4 py-2.5 text-sm font-medium text-slate-700">Ver historial <ArrowRight size={16} /></Link>
            </div>
          </section>
        ) : review ? (
          <section className="overflow-hidden surface">
            <div className="border-b border-slate-100 p-6">
              <p className="text-xs font-semibold uppercase tracking-wider text-emerald-600">Paso 2 de 2 · Revisión</p>
              <h3 ref={statusHeading} tabIndex={-1} className="mt-2 text-lg font-semibold text-slate-900">Revisa antes de guardar</h3>
              <p className="mt-1 text-sm text-slate-500">La operación todavía no se ha registrado.</p>
            </div>
            <dl className="grid gap-5 p-6 sm:grid-cols-2">
              <ReviewItem label="Activo" value={asset?.name ?? ''} />
              <ReviewItem label="Plataforma · Divisa" value={`${asset?.platform} · ${asset?.currency}`} />
              <ReviewItem label="Operación" value={typeLabel ?? ''} />
              <ReviewItem label="Fecha y hora" value={`${form.date.split('-').reverse().join('/')} · ${form.time}`} />
              {isTrade && <><ReviewItem label={byAmount ? 'Unidades calculadas' : 'Unidades'} value={review.result.quantity?.replace('.', ',') ?? '—'} /><ReviewItem label="Precio de ejecución" value={`${form.unitPrice} ${asset?.currency}`} /></>}
              {byAmount && <p className="rounded-lg border border-amber-200 bg-amber-50 p-3 text-xs leading-relaxed text-amber-900 sm:col-span-2">Las unidades se calculan restando los gastos al total pagado y dividiendo por el precio de ejecución, con redondeo a ocho decimales. Compruébalas con tu justificante; si no coinciden, vuelve y utiliza «Unidades compradas». El total pagado se conserva exactamente.</p>}
              {form.type === 'DIVIDEND' && <ReviewItem label="Dividendo bruto" value={`${form.amount} ${asset?.currency}`} />}
              {!isFee && <><ReviewItem label="Comisiones" value={formatMoney(review.result.fees, asset?.currency ?? '')} /><ReviewItem label="Impuestos" value={formatMoney(review.result.taxes, asset?.currency ?? '')} /></>}
              {review.result.notes && <div className="sm:col-span-2"><ReviewItem label="Notas" value={review.result.notes} /></div>}
            </dl>
            <div className="mx-6 rounded-xl bg-slate-50 p-5">
              <p className="text-sm text-slate-500">{amountLabel(form.type)}</p>
              <p className="mt-1 text-3xl font-semibold tabular-nums text-slate-900">{formatMoney(review.result.totalAmount, asset?.currency ?? '')}</p>
              <p className="mt-2 text-xs text-slate-500">{form.type === 'BUY' ? 'Incluye comisiones e impuestos.' : isFee ? 'Se registra como gasto, sin modificar las unidades.' : 'Después de comisiones e impuestos.'}</p>
            </div>
            <div className="flex flex-wrap justify-between gap-3 p-6">
              <button type="button" disabled={busy} onClick={() => { setReview(null); setError(null) }} className="inline-flex items-center gap-2 rounded-lg border border-slate-300 px-4 py-2.5 text-sm font-medium text-slate-700 disabled:opacity-40"><ArrowLeft size={16} /> Editar datos</button>
              <button type="button" disabled={busy} onClick={() => void confirm()} className="inline-flex items-center gap-2 rounded-lg bg-emerald-600 px-4 py-2.5 text-sm font-semibold text-white hover:bg-emerald-700 disabled:opacity-50">{busy ? <LoaderCircle size={16} className="animate-spin" /> : <Check size={16} />}{busy ? 'Guardando…' : 'Confirmar y guardar'}</button>
            </div>
          </section>
        ) : (
          <>
            {creatingAsset && <ManualAssetForm onCancel={() => setCreatingAsset(false)} onCreated={(created) => {
              setAssets((current) => [...current, created])
              change('assetId', String(created.id))
              setCreatingAsset(false)
              setAssetNotice(`Activo «${created.name}» creado y seleccionado. Ahora puedes registrar la operación.`)
            }} />}
            <form onSubmit={(event) => void prepare(event)} className="overflow-hidden surface">
              <div className="border-b border-slate-100 p-6">
                <p className="text-xs font-semibold uppercase tracking-wider text-emerald-600">Paso 1 de 2 · Datos</p>
                <h3 ref={statusHeading} tabIndex={-1} className="mt-2 text-lg font-semibold text-slate-900">Registrar una operación</h3>
                <p className="mt-1 text-sm text-slate-500">Introduce los datos de tu justificante. Los campos opcionales están indicados.</p>
              </div>
              <fieldset disabled={busy || creatingAsset} className="space-y-6 p-6 disabled:opacity-50">
                <div>
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <label htmlFor="manual-asset" className="text-sm font-medium text-slate-700">Activo</label>
                    <button type="button" onClick={() => setCreatingAsset(true)} className="inline-flex items-center gap-1 text-sm font-semibold text-emerald-700 hover:text-emerald-800"><Plus size={16} /> Crear activo</button>
                  </div>
                  <select id="manual-asset" required value={form.assetId} onChange={(event) => change('assetId', event.target.value)} className={inputClass}>
                    <option value="" disabled>{assets.length ? 'Selecciona un activo y su plataforma' : 'Crea tu primer activo para empezar'}</option>
                    {[...assets].sort((a, b) => a.name.localeCompare(b.name)).map((item) => <option key={item.id} value={item.id}>{item.name} · {item.platform} · {item.currency}{item.identifier ? ` · ${item.identifier}` : ''}</option>)}
                  </select>
                  <p className="mt-2 text-xs text-slate-500">{asset ? `Todos los importes de esta operación se registrarán en ${asset.currency}.` : 'Selecciona la plataforma donde realizaste la operación.'}</p>
                </div>
                <fieldset>
                  <legend className="mb-2 text-sm font-medium text-slate-700">Tipo de operación</legend>
                  <div className="grid grid-cols-2 gap-2 lg:grid-cols-4">
                    {operationTypes.map((item) => <label key={item.value} className={`relative cursor-pointer rounded-xl border p-3 transition focus-within:ring-2 focus-within:ring-emerald-500 ${form.type === item.value ? 'border-emerald-500 bg-emerald-50 text-emerald-900' : 'border-slate-200 text-slate-600 hover:bg-slate-50'}`}>
                      <input type="radio" name="manual-type" value={item.value} checked={form.type === item.value} onChange={() => change('type', item.value)} className="sr-only" />
                      <span className="block text-sm font-semibold">{item.label}</span><span className="mt-1 block text-xs">{item.description}</span>
                    </label>)}
                  </div>
                </fieldset>
                {form.type === 'BUY' && <fieldset className="rounded-xl bg-slate-50 p-4">
                  <legend className="px-1 text-sm font-medium text-slate-700">¿Cómo quieres introducir la compra?</legend>
                  <div className="grid gap-3 sm:grid-cols-2">
                    {([{ value: 'UNITS', label: 'Unidades compradas', hint: 'Conozco las participaciones o unidades' }, { value: 'AMOUNT', label: 'Dinero gastado', hint: 'Conozco el total pagado, incluidos gastos' }] as const).map((mode) => (
                      <label key={mode.value} className={`flex cursor-pointer items-start gap-3 rounded-lg border p-3 ${form.purchaseMode === mode.value ? 'border-emerald-500 bg-white' : 'border-slate-200'}`}>
                        <input type="radio" name="purchase-mode" value={mode.value} checked={form.purchaseMode === mode.value} onChange={() => change('purchaseMode', mode.value)} className="mt-1 accent-emerald-600" />
                        <span><span className="block text-sm font-semibold text-slate-800">{mode.label}</span><span className="mt-1 block text-xs text-slate-500">{mode.hint}</span></span>
                      </label>
                    ))}
                  </div>
                </fieldset>}
                <div className="grid gap-4 sm:grid-cols-2">
                  <CalendarField label="Fecha de ejecución" labelClassName="text-sm font-medium text-slate-700" required value={form.date} onChange={value => change('date', value)} className={inputClass} />
                  <label className="text-sm font-medium text-slate-700">Hora<input type="time" required step="1" value={form.time} onChange={(event) => change('time', event.target.value)} className={inputClass} /></label>
                  {isTrade ? <>
                    {byAmount ? <DecimalField label={`Total pagado, incluidos gastos (${asset?.currency ?? 'divisa del activo'})`} value={form.amount} onChange={(value) => change('amount', value)} />
                      : <DecimalField label="Unidades o participaciones" value={form.quantity} onChange={(value) => change('quantity', value)} precision={8} />}
                    <DecimalField label={`Precio unitario de ejecución (${asset?.currency ?? 'divisa del activo'})`} value={form.unitPrice} onChange={(value) => change('unitPrice', value)} precision={8} />
                  </> : <DecimalField label={`${isFee ? 'Importe de la comisión' : 'Dividendo bruto'} (${asset?.currency ?? 'divisa del activo'})`} value={form.amount} onChange={(value) => change('amount', value)} />}
                  {!isFee && <>
                    <DecimalField label={`Comisiones (${asset?.currency ?? 'divisa del activo'})`} value={form.fees} onChange={(value) => change('fees', value)} optional />
                    <DecimalField label={`Impuestos (${asset?.currency ?? 'divisa del activo'})`} value={form.taxes} onChange={(value) => change('taxes', value)} optional />
                  </>}
                </div>
                {byAmount && <p className="rounded-lg border border-emerald-100 bg-emerald-50 p-3 text-xs leading-relaxed text-emerald-900">Necesitas el precio unitario al que se ejecutó tu compra. El buscador identifica el instrumento; su cotización actual no sustituye al precio de tu operación. Verás las unidades calculadas al revisar.</p>}
                <p className="text-xs leading-relaxed text-slate-500">Puedes usar coma o punto decimal, sin separadores de miles. {isFee ? 'Esta comisión no modifica las unidades del activo.' : 'Si no hubo comisiones o impuestos, deja esos campos vacíos.'} Si desconoces la hora, conserva 00:00.</p>
                <label className="block text-sm font-medium text-slate-700">Notas <span className="font-normal text-slate-400">(opcional)</span><textarea rows={3} maxLength={1000} value={form.notes} onChange={(event) => change('notes', event.target.value)} placeholder="Referencia del justificante u otros detalles" className={`${inputClass} resize-y`} /></label>
                <div className="flex justify-end border-t border-slate-100 pt-5">
                  <button type="submit" disabled={!asset} className="inline-flex items-center gap-2 rounded-lg bg-emerald-600 px-5 py-2.5 text-sm font-semibold text-white hover:bg-emerald-700 disabled:cursor-not-allowed disabled:opacity-40">{busy ? <LoaderCircle size={16} className="animate-spin" /> : <ArrowRight size={16} />}{busy ? 'Validando…' : 'Revisar operación'}</button>
                </div>
              </fieldset>
            </form>
          </>
        )}
      </div>
      <aside className="rounded-2xl border border-slate-200 bg-slate-50 p-5">
        <ShieldCheck size={24} className="text-emerald-600" />
        <h3 className="mt-3 font-semibold text-slate-900">Tu justificante, tu referencia</h3>
        <p className="mt-2 text-sm leading-relaxed text-slate-600">Registra operaciones de cualquier plataforma sin preparar un archivo.</p>
        <ol className="mt-5 space-y-4 text-sm text-slate-600">
          <li><span className="font-semibold text-slate-800">1. Identifica el activo.</span> Comprueba la plataforma y la divisa.</li>
          <li><span className="font-semibold text-slate-800">2. Revisa los datos.</span> Se validarán las unidades disponibles y el importe antes de guardar.</li>
          <li><span className="font-semibold text-slate-800">3. Confirma una vez.</span> Cada registro manual crea una operación nueva. Comprueba que no la hayas importado antes.</li>
        </ol>
        <p className="mt-5 border-t border-slate-200 pt-4 text-xs leading-relaxed text-slate-500">Las compras incluyen gastos; las ventas y dividendos muestran el neto. Registrar una operación no actualiza la cotización de mercado.</p>
      </aside>
    </div>
  )
}

function DecimalField({ label, value, onChange, precision = 2, optional = false }: {
  label: string; value: string; onChange: (value: string) => void; precision?: number; optional?: boolean
}) {
  return <label className="text-sm font-medium text-slate-700">{label} {optional && <span className="font-normal text-slate-400">(opcional)</span>}
    <input type="text" inputMode="decimal" required={!optional} value={value} onChange={(event) => onChange(event.target.value)}
      pattern={`[0-9]{1,${precision === 8 ? 12 : 18}}([.,][0-9]{1,${precision}})?`}
      title={`Introduce un número sin separadores de miles, con hasta ${precision} decimales.`} placeholder={optional ? '0,00' : precision === 8 ? 'Ej. 10,125' : 'Ej. 25,50'} className={inputClass} />
  </label>
}

function ReviewItem({ label, value }: { label: string; value: string }) {
  return <div className="min-w-0"><dt className="text-xs text-slate-500">{label}</dt><dd className="mt-1 whitespace-pre-wrap break-words text-sm font-medium text-slate-900">{value}</dd></div>
}
