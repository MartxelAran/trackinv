import { useEffect, useRef, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { Download, Upload } from 'lucide-react'
import PageHeading from '../components/PageHeading'
import { useWorkspace } from '../contexts/WorkspaceContext'
import { downloadPortfolio, previewBackup, restoreBackup } from '../services/portfolioFeaturesService'
import { getImportErrorMessage } from '../services/importService'
import type { BackupPreview, BackupRestored } from '../types/portfolioFeatures'

export default function Backup() {
  const { activePortfolio, refreshPortfolios, selectPortfolio } = useWorkspace()
  const navigate = useNavigate()
  const [file, setFile] = useState<File | null>(null)
  const [preview, setPreview] = useState<BackupPreview | null>(null)
  const [restored, setRestored] = useState<BackupRestored | null>(null)
  const [busy, setBusy] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [message, setMessage] = useState<string | null>(null)
  const pending = useRef(false)
  const controller = useRef<AbortController | null>(null)
  useEffect(() => () => controller.current?.abort(), [])
  async function download(kind: 'json' | 'assets' | 'transactions') {
    if (pending.current) return
    pending.current = true; setBusy(kind); setError(null); setMessage(null)
    try { await downloadPortfolio(kind); setMessage('Archivo descargado. Guarda el JSON para poder recuperar la cartera.') }
    catch (failure) { setError(getImportErrorMessage(failure)) }
    finally { pending.current = false; setBusy(null) }
  }
  async function review() {
    if (!file || pending.current) return
    pending.current = true; setBusy('preview'); setError(null); setPreview(null); setRestored(null)
    const request = new AbortController(); controller.current = request
    try { const result = await previewBackup(file, request.signal); if (!request.signal.aborted) setPreview(result) }
    catch (failure) { if (!request.signal.aborted) setError(getImportErrorMessage(failure)) }
    finally { pending.current = false; if (!request.signal.aborted) setBusy(null) }
  }
  async function restore() {
    if (!file || !preview || pending.current) return
    pending.current = true; setBusy('restore'); setError(null)
    try {
      const result = await restoreBackup(file, preview.digest)
      setRestored(result); setPreview(null)
      await refreshPortfolios()
    } catch (failure) { setError(getImportErrorMessage(failure)) }
    finally { pending.current = false; setBusy(null) }
  }
  return <main className="page-shell">
    <PageHeading eyebrow="Tus datos" title="Exportación y copias" description="Descarga una copia de la cartera seleccionada o recupera un archivo de Trackinv en una cartera independiente." />
    {error && <p role="alert" className="rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-800">{error}</p>}
    {message && <p role="status" className="rounded-xl bg-emerald-50 p-4 text-sm text-emerald-800">{message}</p>}
    <section className="surface space-y-4 p-5"><p className="section-eyebrow">Cartera seleccionada</p><h2 className="break-words text-lg font-semibold text-slate-900">{activePortfolio?.name}</h2><p className="text-sm leading-6 text-slate-500">La copia JSON conserva activos, operaciones con todos sus decimales, objetivos, distribuciones, planes de aportación y sus vínculos, y la lista de seguimiento. Selecciona otra cartera en el encabezado para exportarla.</p>
      <button disabled={busy !== null} onClick={() => void download('json')} className="primary-action"><Download size={16} />{busy === 'json' ? 'Preparando copia…' : 'Descargar copia recuperable (JSON)'}</button>
      <div className="flex flex-wrap gap-2 border-t border-slate-100 pt-4"><button disabled={busy !== null} onClick={() => void download('assets')} className="secondary-action">Activos en CSV</button><button disabled={busy !== null} onClick={() => void download('transactions')} className="secondary-action">Operaciones en CSV</button></div><p className="text-xs text-slate-500">Los CSV son para consulta en hojas de cálculo. La recuperación utiliza el JSON. La copia contiene datos personales de inversión; guárdala en un lugar privado.</p>
    </section>
    <section className="surface space-y-4 p-5" aria-label="Recuperar copia"><h2 className="font-semibold text-slate-900">Recuperar una cartera</h2><p className="text-sm leading-6 text-slate-500">Elige un JSON exportado por Trackinv (máximo 10 MB). Primero revisaremos sus datos. La recuperación crea una cartera nueva y no sobrescribe tus inversiones.</p>
      <label className="block text-xs font-medium text-slate-600">Copia de Trackinv<input type="file" accept=".json,application/json" disabled={busy !== null} className="mt-2 block w-full min-w-0 rounded-xl border border-slate-200 p-3 text-sm text-slate-700" onChange={event => { controller.current?.abort(); setFile(event.target.files?.[0] ?? null); setPreview(null); setRestored(null); setError(null); setMessage(null) }} /></label>
      <button className="secondary-action" disabled={!file || busy !== null} onClick={() => void review()}><Upload size={16} />{busy === 'preview' ? 'Validando…' : 'Revisar copia'}</button>
      {preview && <div className="space-y-4 rounded-xl border border-slate-200 bg-slate-50 p-4"><h3 className="break-words font-semibold text-slate-800">{preview.name}</h3><dl className="grid grid-cols-2 gap-3 text-xs sm:grid-cols-3">{[['Activos', preview.assets], ['Operaciones', preview.transactions], ['Planes', preview.contributions], ['Aportaciones vinculadas', preview.completions], ['En seguimiento', preview.watchlist]].map(([label, value]) => <div key={label}><dt className="text-slate-500">{label}</dt><dd className="mt-1 font-semibold text-slate-900">{value}</dd></div>)}</dl><ul className="list-disc space-y-2 pl-4 text-xs leading-5 text-slate-600">{preview.warnings.map(warning => <li key={warning}>{warning}</li>)}</ul><button className="primary-action" disabled={busy !== null} onClick={() => void restore()}>{busy === 'restore' ? 'Recuperando…' : preview.restoredPortfolioId ? 'Recuperar cartera existente' : 'Confirmar recuperación en una cartera nueva'}</button></div>}
      {restored && <div role="status" className="space-y-3 rounded-xl bg-emerald-50 p-4"><p className="text-sm text-emerald-800">{restored.alreadyRestored ? 'Este archivo ya estaba recuperado. Se conserva la misma cartera.' : 'Cartera recuperada correctamente.'} {restored.name}</p><button disabled={busy !== null} className="secondary-action" onClick={() => { selectPortfolio(restored.portfolioId); navigate('/evolution') }}>Abrir cartera recuperada</button></div>}
    </section>
  </main>
}
