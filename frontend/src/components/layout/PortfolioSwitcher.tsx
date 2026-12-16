import { useRef, useState } from 'react'
import type { FormEvent } from 'react'
import { FolderPlus, LoaderCircle, Pencil, Trash2, X } from 'lucide-react'
import { useNavigate } from 'react-router-dom'
import { useWorkspace } from '../../contexts/WorkspaceContext'
import { getImportErrorMessage } from '../../services/importService'
import type { Portfolio } from '../../types/workspace'
import PortfolioDeleteDialog from './PortfolioDeleteDialog'

export default function PortfolioSwitcher() {
  const { activePortfolio, portfolios, selectPortfolio, savePortfolio, deletePortfolio } = useWorkspace()
  const navigate = useNavigate()
  const [mode, setMode] = useState<'CREATE' | 'EDIT' | null>(null)
  const [name, setName] = useState('')
  const [description, setDescription] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [portfolioToDelete, setPortfolioToDelete] = useState<Portfolio | null>(null)
  const pending = useRef(false)

  function open(edit: boolean) {
    setMode(edit ? 'EDIT' : 'CREATE')
    setName(edit ? activePortfolio?.name ?? '' : '')
    setDescription(edit ? activePortfolio?.description ?? '' : '')
    setError(null)
  }

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (pending.current) return
    pending.current = true; setBusy(true); setError(null)
    try {
      await savePortfolio({ name: name.trim(), description: description.trim() }, mode === 'EDIT' ? activePortfolio?.id : undefined)
      setMode(null)
    } catch (requestError) { setError(getImportErrorMessage(requestError)) }
    finally { pending.current = false; setBusy(false) }
  }

  async function removePortfolio(id: number) {
    await deletePortfolio(id)
    setPortfolioToDelete(null)
    setMode(null)
    void navigate('/dashboard', { replace: true })
    requestAnimationFrame(() => {
      window.scrollTo({ left: 0, top: 0, behavior: 'instant' })
      document.getElementById('workspace-content')?.focus({ preventScroll: true })
    })
  }

  return <section className="relative w-full lg:w-[430px]" aria-label="Selección de cartera">
    <div className="flex flex-wrap items-end gap-2">
      <label className="min-w-0 flex-1 text-[10px] font-medium text-slate-500">Cartera activa
        <select value={activePortfolio?.id ?? ''} disabled={mode !== null} onChange={(event) => selectPortfolio(Number(event.target.value))} className="mt-1 w-full rounded-lg border border-slate-200 bg-slate-50 px-3 py-2 text-sm font-semibold text-slate-800 focus:border-emerald-500 focus:outline-none focus:ring-2 focus:ring-emerald-100 disabled:opacity-50">
          {!activePortfolio && <option value="">Crea tu primera cartera</option>}
          {portfolios.map((portfolio) => <option key={portfolio.id} value={portfolio.id}>{portfolio.name}</option>)}
        </select>
      </label>
      {activePortfolio && <button type="button" disabled={mode !== null} onClick={() => open(true)} aria-label="Editar nombre y objetivo de la cartera" title="Editar cartera" className="rounded-lg border border-slate-200 p-2.5 text-slate-500 hover:bg-slate-50 disabled:opacity-40"><Pencil size={17} /></button>}
      <button type="button" disabled={mode !== null} onClick={() => open(false)} className="inline-flex min-h-10 items-center gap-2 rounded-xl bg-emerald-700 px-3 py-2.5 text-[11px] font-semibold text-white hover:bg-emerald-800 disabled:opacity-40"><FolderPlus size={15} /><span>Nueva cartera</span></button>
    </div>
    {activePortfolio?.description && !mode && <p className="portfolio-description mt-1.5 truncate text-[10px] leading-4 text-slate-500" title={activePortfolio.description}>{activePortfolio.description}</p>}
    {mode && <form onSubmit={(event) => void submit(event)} className="absolute right-0 top-full z-40 mt-3 max-h-[calc(100dvh_-_8rem)] w-full overflow-y-auto rounded-xl border border-emerald-200 bg-white p-4 shadow-xl">
      <fieldset disabled={busy} className="space-y-3 disabled:opacity-60">
        <div className="flex items-center justify-between"><h3 className="text-sm font-semibold text-slate-900">{mode === 'EDIT' ? 'Nombre y objetivo' : 'Una cartera para tu próximo objetivo'}</h3><button type="button" onClick={() => setMode(null)} aria-label="Cerrar formulario de cartera" className="p-1 text-slate-500"><X size={17} /></button></div>
        <label className="block text-xs font-medium text-slate-600">Nombre<input autoFocus required maxLength={100} value={name} onChange={(event) => setName(event.target.value)} placeholder="Ej. Inversión para mi hijo" className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm" /></label>
        {mode === 'CREATE' && <div className="flex flex-wrap gap-2">{['Largo plazo', 'Corto plazo', 'Para mi hijo'].map((idea) => <button key={idea} type="button" onClick={() => setName(idea)} className="rounded-full border border-emerald-200 bg-white px-2.5 py-1 text-xs text-emerald-700">{idea}</button>)}</div>}
        <label className="block text-xs font-medium text-slate-600">Objetivo o descripción <span className="font-normal">(opcional)</span><textarea rows={2} maxLength={500} value={description} onChange={(event) => setDescription(event.target.value)} className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm" /></label>
        <p className="text-xs leading-5 text-slate-500">{mode === 'CREATE' ? 'La nueva cartera comienza vacía. Sus activos, operaciones e importaciones se guardarán por separado.' : 'Cambiar el nombre o el objetivo conserva todos los activos y operaciones.'}</p>
        {error && <p role="alert" className="rounded-lg bg-red-50 p-3 text-xs text-red-800">{error}</p>}
        <div className="flex justify-end gap-2"><button type="button" onClick={() => setMode(null)} className="rounded-lg border border-slate-300 px-3 py-2 text-xs font-medium text-slate-600">Cancelar</button><button type="submit" className="inline-flex items-center gap-2 rounded-lg bg-slate-900 px-3 py-2 text-xs font-semibold text-white">{busy && <LoaderCircle size={15} className="animate-spin" />}{busy ? 'Guardando…' : mode === 'EDIT' ? 'Guardar cambios' : 'Crear y abrir cartera'}</button></div>
        {mode === 'EDIT' && activePortfolio && (
          <div className="border-t border-slate-200 pt-2">
            <button type="button" aria-haspopup="dialog" onClick={() => setPortfolioToDelete(activePortfolio)}
              className="inline-flex min-h-10 items-center gap-2 rounded-lg px-2 text-xs font-medium text-red-700 hover:bg-red-50">
              <Trash2 size={15} aria-hidden="true" /> Eliminar cartera
            </button>
          </div>
        )}
      </fieldset>
    </form>}
    {portfolioToDelete && (
      <PortfolioDeleteDialog portfolio={portfolioToDelete} onCancel={() => setPortfolioToDelete(null)} onDelete={removePortfolio} />
    )}
  </section>
}
