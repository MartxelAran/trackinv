import { useId, useRef, useState } from 'react'
import { AlertCircle, CheckCircle2, FileSpreadsheet, LoaderCircle, Upload } from 'lucide-react'
import { Link } from 'react-router-dom'
import { getImportErrorMessage, importInversis, previewInversis } from '../../services/importService'
import type { InversisPreview, InversisRow } from '../../services/importService'
import { useWorkspace } from '../../contexts/WorkspaceContext'

const labels: Record<InversisRow['status'], string> = {
  READY: 'Lista para importar', POSSIBLE_DUPLICATE: 'Revisar coincidencia', ALREADY_IMPORTED: 'Ya importada',
  ERROR: 'Datos no válidos', UNSUPPORTED: 'No admitida', REPEATED_IN_FILE: 'Repetida en el archivo',
}

function amount(value: string | null, currency: string) {
  return value === null ? '—' : `${value.replace('.', ',')} ${currency}`
}

function counted(value: number, singular: string, plural: string) { return `${value} ${value === 1 ? singular : plural}` }
function hasDifference(value: string | null) { return value !== null && !/^[+-]?0(?:\.0+)?$/.test(value) }
function signedAmount(value: string | null, currency: string) {
  return value !== null && hasDifference(value) && !value.startsWith('-') ? `+${amount(value, currency)}` : amount(value, currency)
}

export default function InversisImportPanel() {
  const inputId = useId()
  const { activePortfolio } = useWorkspace()
  const [file, setFile] = useState<File | null>(null)
  const [preview, setPreview] = useState<InversisPreview | null>(null)
  const [confirmed, setConfirmed] = useState<string[]>([])
  const [acceptDifferences, setAcceptDifferences] = useState(false)
  const [busy, setBusy] = useState<'PREVIEW' | 'IMPORT' | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [notice, setNotice] = useState<string | null>(null)
  const pending = useRef(false)
  const selectedCount = (preview?.readyRows ?? 0) + confirmed.length
  const differingSelectedRows = preview?.rows.filter((row) => (row.status === 'READY'
    || row.status === 'POSSIBLE_DUPLICATE' && confirmed.includes(row.operationId)) && hasDifference(row.difference)) ?? []
  const needsConfirmation = differingSelectedRows.length > 0 && !acceptDifferences

  async function load(selectedFile: File) {
    if (pending.current) return
    setFile(null); setPreview(null); setConfirmed([]); setAcceptDifferences(false); setError(null); setNotice(null)
    if (selectedFile.size > 1_048_576) { setError('El archivo no puede superar 1 MB.'); return }
    if (!/\.(xls|html?)$/i.test(selectedFile.name)) {
      setError('Selecciona el .xls original de movimientos de Inversis. También se admite su tabla HTML, sin convertir a XLSX.'); return
    }
    pending.current = true; setBusy('PREVIEW')
    try { setPreview(await previewInversis(selectedFile)); setFile(selectedFile) }
    catch (requestError) { setError(getImportErrorMessage(requestError)) }
    finally { pending.current = false; setBusy(null) }
  }

  async function confirmImport() {
    if (!file || selectedCount === 0 || pending.current || needsConfirmation) return
    pending.current = true; setBusy('IMPORT'); setError(null); setNotice(null)
    try {
      const result = await importInversis(file, confirmed, acceptDifferences)
      // Discard actionable rows immediately after success, even if refreshing the preview fails.
      setPreview(null); setConfirmed([]); setAcceptDifferences(false)
      setNotice(`Resultado: ${counted(result.importedRows, 'suscripción importada', 'suscripciones importadas')}, ${counted(result.createdAssets, 'activo creado', 'activos creados')} y ${counted(result.skippedRows, 'fila omitida', 'filas omitidas')}.`)
      try { setPreview(await previewInversis(file)) }
      catch { setError('La importación se ha guardado, pero no se ha podido actualizar la vista previa. Vuelve a seleccionar el archivo para comprobarlo.'); setFile(null) }
    } catch (requestError) { setError(getImportErrorMessage(requestError)) }
    finally { pending.current = false; setBusy(null) }
  }

  return <section className="space-y-5" aria-label="Importación Inversis">
    <div className="surface p-5 sm:p-6">
      <div className="flex items-start gap-3"><FileSpreadsheet size={25} className="shrink-0 text-emerald-600" /><div>
        <h3 className="font-semibold text-slate-900">MyInvestor a través de Inversis</h3>
        <p className="mt-1 text-sm leading-6 text-slate-500">Importa suscripciones de fondos ejecutadas desde la exportación de movimientos. Se guardarán en <strong className="font-semibold text-slate-700">{activePortfolio?.name}</strong>, bajo la plataforma MyInvestor.</p>
      </div></div>
      <label htmlFor={inputId} className={`mt-5 flex flex-col items-center rounded-xl border-2 border-dashed border-slate-300 p-7 text-center transition focus-within:ring-2 focus-within:ring-emerald-500 ${busy ? 'cursor-wait opacity-50' : 'cursor-pointer hover:border-emerald-400 hover:bg-emerald-50/30'}`}>
        <Upload size={27} className="text-slate-400" /><span className="mt-3 text-sm font-semibold text-slate-800">{file?.name ?? 'Seleccionar salida.xls de Inversis'}</span>
        <span className="mt-1 text-xs text-slate-500">Archivo original .xls con tabla HTML · Máximo 1 MB · Se revisará antes de guardar</span>
        <input id={inputId} type="file" accept=".xls,.html,.htm,application/vnd.ms-excel,text/html" disabled={busy !== null} className="sr-only" onChange={(event) => {
          const selectedFile = event.target.files?.[0]
          event.target.value = ''
          if (selectedFile) void load(selectedFile)
        }} />
      </label>
    </div>
    <div className="rounded-xl border border-amber-200 bg-amber-50 p-4 text-sm leading-6 text-amber-900">
      <p>Se conservan las participaciones, el precio neto, el importe neto y las fechas del archivo. La fecha de operación se usa para la compra y la liquidación se conserva en las notas; como no hay hora, se registra 00:00.</p>
      <p className="mt-2">El archivo no desglosa comisiones ni impuestos: no se deducen ni se añaden gastos supuestos. Este importador admite suscripciones de fondos; ventas, traspasos y otros movimientos se omiten y se muestran para revisión.</p>
    </div>
    {busy && <p role="status" className="flex items-center gap-2 text-sm text-slate-500"><LoaderCircle size={17} className="animate-spin" />{busy === 'PREVIEW' ? 'Leyendo y comprobando movimientos…' : 'Guardando suscripciones…'}</p>}
    {error && <p role="alert" className="flex items-start gap-2 rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-800"><AlertCircle size={18} className="shrink-0" />{error}</p>}
    {notice && <div role="status" className="rounded-xl border border-emerald-200 bg-emerald-50 p-4 text-sm text-emerald-800"><p className="flex items-start gap-2"><CheckCircle2 size={18} className="shrink-0" />{notice}</p><Link to="/transactions" className="mt-2 inline-block font-semibold underline">Ver historial de operaciones</Link></div>}
    {preview && <>
      <div className="grid grid-cols-2 gap-3 lg:grid-cols-4">
        {[
          ['Movimientos', preview.totalRows], ['Listas para importar', preview.readyRows],
          ['Posibles coincidencias', preview.possibleDuplicateRows], ['Ya importadas o repetidas', preview.alreadyImportedRows],
        ].map(([label, count]) => <div key={label} className="rounded-xl border border-slate-200 bg-white p-4"><p className="text-xs text-slate-500">{label}</p><p className="mt-2 text-2xl font-semibold text-slate-900">{count}</p></div>)}
      </div>
      {preview.possibleDuplicateRows > 0 && <div className="rounded-xl border border-amber-200 bg-amber-50 p-4 text-sm leading-6 text-amber-900">
        Hay compras próximas con el mismo ISIN y unidades o importe similares. Pueden ser órdenes de MyInvestor que ya importaste. Se omiten por defecto; marca una fila solo si has comprobado que es una compra distinta. No se reemplazará ni se corregirá ninguna operación existente.
      </div>}
      {differingSelectedRows.length > 0 && <div className={`rounded-xl border p-4 text-sm leading-6 ${acceptDifferences ? 'border-emerald-200 bg-emerald-50 text-emerald-900' : 'border-amber-200 bg-amber-50 text-amber-900'}`}>
        <p className="font-semibold">{counted(differingSelectedRows.length, 'operación seleccionada con diferencia', 'operaciones seleccionadas con diferencias')}</p>
        <p className="mt-1">La tabla muestra el cálculo de participaciones × precio redondeado a dos decimales y la diferencia: neto del archivo menos cálculo. Un signo + indica que el neto del archivo es mayor.</p>
        <label className="mt-3 flex cursor-pointer items-start gap-3 font-medium"><input id={`${inputId}-differences`} type="checkbox" disabled={busy !== null} checked={acceptDifferences} onChange={(event) => { setAcceptDifferences(event.currentTarget.checked); setError(null) }} className="mt-1.5 accent-emerald-600" />He revisado las diferencias y confirmo que los datos del archivo son correctos. Conservar participaciones, precio e importe neto originales.</label>
        {acceptDifferences && <p role="status" className="mt-2 text-xs">Diferencias confirmadas para este lote. Puedes importar los valores originales.</p>}
      </div>}
      <div className="overflow-hidden surface">
        <div className="flex flex-wrap items-center justify-between gap-4 border-b border-slate-100 p-5">
          <div><h3 className="font-semibold text-slate-900">Vista previa de movimientos</h3><p className="mt-1 text-xs leading-5 text-slate-500">Hasta {counted(preview.newAssets, 'fondo nuevo', 'fondos nuevos')} según las filas seleccionadas. {counted(preview.invalidRows, 'fila con errores', 'filas con errores')} y {counted(preview.unsupportedRows, 'movimiento no admitido', 'movimientos no admitidos')}.</p></div>
          <div className="space-y-1"><button type="button" disabled={busy !== null || selectedCount === 0 || needsConfirmation} onClick={() => void confirmImport()} className="inline-flex items-center gap-2 rounded-lg bg-emerald-600 px-4 py-2.5 text-sm font-semibold text-white hover:bg-emerald-700 disabled:cursor-not-allowed disabled:opacity-40"><Upload size={16} />Importar {counted(selectedCount, 'suscripción', 'suscripciones')}</button>{needsConfirmation && <p className="text-xs text-amber-800">Confirma las diferencias para continuar.</p>}</div>
        </div>
        <div className="overflow-x-auto"><table className="w-full min-w-[1200px] text-left text-sm">
          <thead className="bg-slate-50 text-xs uppercase text-slate-500"><tr>{['Operación / liquidación', 'Fondo / ISIN', 'Participaciones', 'Precio neto', 'Neto del archivo', 'Cálculo uds. × precio', 'Diferencia neto − cálculo', 'Revisión'].map((title) => <th key={title} className="px-4 py-3 font-medium">{title}</th>)}</tr></thead>
          <tbody className="divide-y divide-slate-100">{preview.rows.map((row) => <tr key={row.rowNumber} className={row.status === 'POSSIBLE_DUPLICATE' ? 'bg-amber-50/30' : ''}>
            <td className="whitespace-nowrap px-4 py-4 align-top text-slate-700"><span className="block">{row.date ?? '—'}</span><span className="mt-1 block text-xs text-slate-400">Liq. {row.settlementDate ?? '—'}</span><span className="mt-1 block font-mono text-xs text-slate-400">Ref. {row.operationId || '—'}</span></td>
            <td className="px-4 py-4 align-top"><p className="font-medium text-slate-800">{row.name || '—'}</p><p className="mt-1 font-mono text-xs text-slate-500">{row.isin || '—'}</p><p className="mt-1 text-xs text-slate-400">{row.operation}</p></td>
            <td className="px-4 py-4 align-top tabular-nums text-slate-700">{row.quantity?.replace('.', ',') ?? '—'}</td>
            <td className="whitespace-nowrap px-4 py-4 align-top tabular-nums text-slate-700">{amount(row.unitPrice, row.currency)}</td>
            <td className="whitespace-nowrap px-4 py-4 align-top tabular-nums text-slate-700">{amount(row.totalAmount, row.currency)}</td>
            <td className="whitespace-nowrap px-4 py-4 align-top tabular-nums text-slate-500">{amount(row.calculatedAmount, row.currency)}</td>
            <td className={`whitespace-nowrap px-4 py-4 align-top font-medium tabular-nums ${hasDifference(row.difference) ? 'text-amber-800' : 'text-slate-400'}`}>{signedAmount(row.difference, row.currency)}</td>
            <td className="min-w-80 px-4 py-4 align-top"><span className={`rounded-full px-2.5 py-1 text-xs font-medium ${row.status === 'READY' ? 'bg-emerald-50 text-emerald-700' : row.status === 'ERROR' ? 'bg-red-50 text-red-700' : 'bg-slate-100 text-slate-600'}`}>{labels[row.status]}</span>
              {row.message && <p className="mt-2 text-xs leading-5 text-slate-500">{row.message}</p>}
              {row.warning && <p className={`mt-2 text-xs leading-5 ${acceptDifferences && (row.status === 'READY' || confirmed.includes(row.operationId)) ? 'text-emerald-700' : 'text-amber-800'}`}>{acceptDifferences && (row.status === 'READY' || confirmed.includes(row.operationId)) ? 'Datos del archivo revisados y confirmados.' : row.warning}</p>}
              {row.matches.length > 0 && <ul className="mt-2 space-y-1 text-xs text-slate-600">{row.matches.map((match) => <li key={match.transactionId}>#{match.transactionId} · {match.date}{match.orderDate ? ' (orden)' : ''} · {match.quantity ?? '?'} uds. · {amount(match.totalAmount, row.currency)}{match.estimated ? ' (estimado)' : ''}</li>)}</ul>}
              {row.status === 'POSSIBLE_DUPLICATE' && <label className="mt-3 flex items-start gap-2 text-xs font-medium leading-5 text-amber-900"><input type="checkbox" disabled={busy !== null} checked={confirmed.includes(row.operationId)} onChange={(event) => {
                const checked = event.currentTarget.checked
                setAcceptDifferences(false)
                setConfirmed((current) => checked ? [...new Set([...current, row.operationId])] : current.filter((id) => id !== row.operationId))
              }} className="mt-1 accent-emerald-600" />He comprobado que es una compra distinta; importarla también.</label>}
            </td>
          </tr>)}</tbody>
        </table></div>
      </div>
    </>}
  </section>
}
