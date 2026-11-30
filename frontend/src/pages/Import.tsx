
import { useMemo, useState } from 'react'
import { AlertCircle, Check, FileUp, LoaderCircle, Upload } from 'lucide-react'
import {
  createAssetFromImport,
  getImportErrorMessage,
  importTradeRepublicPurchases,
  importMyInvestorOrders,
  previewTradeRepublicPurchases,
  previewMyInvestorOrders,
  type AssetType,
  type MyInvestorOrderPreview,
  type TradeRepublicImportPreview,
} from '../services/importService'

const assetTypes: { value: AssetType; label: string }[] = [
  { value: 'FUND', label: 'Fondo' },
  { value: 'ETF', label: 'ETF' },
  { value: 'STOCK', label: 'Acción' },
  { value: 'CRYPTO', label: 'Criptoactivo' },
  { value: 'OTHER', label: 'Otro' },
]

function formatAmount(amount: string | null) {
  if (!amount) return '—'
  return `${amount} €`
}

function MyInvestorImportPanel() {
  const [file, setFile] = useState<File | null>(null)
  const [preview, setPreview] = useState<MyInvestorOrderPreview | null>(null)
  const [loading, setLoading] = useState(false)
  const [importing, setImporting] = useState(false)
  const [creatingIsin, setCreatingIsin] = useState<string | null>(null)
  const [assetNames, setAssetNames] = useState<Record<string, string>>({})
  const [assetTypesByIsin, setAssetTypesByIsin] = useState<Record<string, AssetType | ''>>({})
  const [error, setError] = useState<string | null>(null)
  const [notice, setNotice] = useState<string | null>(null)

  const unmappedIsins = useMemo(() => {
    if (!preview) return []
    return [...new Set(preview.rows
      .filter((row) => row.status.toLowerCase() === 'finalizada'
        && row.assetId === null
        && !row.alreadyImported
        && row.estimatedAmount !== null
        && row.quantity !== null)
      .map((row) => row.isin))]
  }, [preview])

  async function loadPreview(selectedFile: File) {
    setLoading(true)
    setError(null)
    setNotice(null)
    try {
      setPreview(await previewMyInvestorOrders(selectedFile))
    } catch (previewError) {
      setPreview(null)
      setError(getImportErrorMessage(previewError))
    } finally {
      setLoading(false)
    }
  }

  async function onFileSelected(selectedFile?: File) {
    if (!selectedFile) return
    if (!selectedFile.name.toLowerCase().endsWith('.csv')) {
      setError('Selecciona un archivo CSV de órdenes de MyInvestor.')
      return
    }
    setFile(selectedFile)
    await loadPreview(selectedFile)
  }

  async function onCreateAsset(isin: string) {
    const name = assetNames[isin]?.trim()
    const assetType = assetTypesByIsin[isin]
    if (!name || !assetType || !file) return

    setCreatingIsin(isin)
    setError(null)
    try {
      await createAssetFromImport({
        name,
        identifier: isin,
        assetType,
        platform: 'MyInvestor',
        currency: 'EUR',
      })
      await loadPreview(file)
      setNotice(`Activo creado para ${isin}.`)
    } catch (createError) {
      setError(getImportErrorMessage(createError))
    } finally {
      setCreatingIsin(null)
    }
  }

  async function onImport() {
    if (!file || !preview || preview.importableRows === 0) return
    setImporting(true)
    setError(null)
    setNotice(null)
    try {
      const result = await importMyInvestorOrders(file)
      await loadPreview(file)
      setNotice(`Importadas ${result.importedRows} órdenes finalizadas. ${result.skippedRows} filas omitidas.`)
    } catch (importError) {
      setError(getImportErrorMessage(importError))
    } finally {
      setImporting(false)
    }
  }

  return (
    <div className="space-y-6">
      <div>
        <h2 className="text-xl font-bold text-slate-900">Importar operaciones</h2>
        <p className="mt-1 text-sm text-slate-500">
          Importa órdenes finalizadas de MyInvestor y revisa sus datos antes de guardarlas.
        </p>
      </div>

      <label className="block cursor-pointer rounded-2xl border-2 border-dashed border-slate-300 bg-white p-10 text-center transition hover:border-emerald-400">
        <FileUp className="mx-auto text-emerald-500" size={40} />

        <h3 className="mt-4 font-semibold text-slate-800">
          {file ? file.name : 'Selecciona el CSV de órdenes'}
        </h3>

        <p className="mt-2 text-sm text-slate-500">
          Se procesarán las filas con estado Finalizada. Las canceladas o rechazadas se omitirán.
        </p>

        <p className="mt-4 text-xs text-slate-400">
          Formato admitido: .CSV de órdenes de MyInvestor
        </p>
        <input
          type="file"
          accept=".csv,text/csv"
          className="sr-only"
          onChange={(event) => void onFileSelected(event.target.files?.[0])}
        />
      </label>

      {(loading || importing) && (
        <p className="flex items-center gap-2 text-sm text-slate-500">
          <LoaderCircle className="animate-spin" size={16} />
          {loading ? 'Analizando el CSV…' : 'Importando órdenes…'}
        </p>
      )}

      {error && (
        <div role="alert" className="flex items-start gap-3 rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-800">
          <AlertCircle className="mt-0.5 shrink-0" size={18} />
          <span>{error}</span>
        </div>
      )}

      {notice && (
        <div role="status" className="flex items-start gap-3 rounded-xl border border-emerald-200 bg-emerald-50 p-4 text-sm text-emerald-800">
          <Check className="mt-0.5 shrink-0" size={18} />
          <span>{notice}</span>
        </div>
      )}

      {preview && (
        <>
          <section className="grid gap-4 sm:grid-cols-3">
            <Summary label="Filas detectadas" value={preview.totalRows} />
            <Summary label="Listas para importar" value={preview.importableRows} />
            <Summary label="Omitidas o pendientes" value={preview.skippedRows} />
          </section>

          <div className="rounded-xl border border-amber-200 bg-amber-50 p-4 text-sm text-amber-900">
            Las filas importadas se registrarán como compras. El importe se marcará como estimado y la fecha se conservará como fecha de orden; si el CSV no incluye hora, se usará 00:00.
          </div>

          {unmappedIsins.length > 0 && (
            <section className="space-y-3 rounded-2xl border border-slate-200 bg-white p-6">
              <div>
                <h3 className="font-semibold text-slate-900">Crea los activos que faltan</h3>
                <p className="mt-1 text-sm text-slate-500">
                  El CSV incluye ISIN, pero no el nombre ni el tipo de activo. Indica esos datos para vincular las órdenes.
                </p>
              </div>
              {unmappedIsins.map((isin) => (
                <div key={isin} className="grid gap-3 border-t border-slate-100 pt-4 md:grid-cols-[1fr_180px_auto] md:items-end">
                  <label className="space-y-1 text-sm font-medium text-slate-700">
                    <span>Nombre del activo · {isin}</span>
                    <input
                      value={assetNames[isin] ?? ''}
                      onChange={(event) => setAssetNames((current) => ({ ...current, [isin]: event.target.value }))}
                      className="w-full rounded-lg border border-slate-300 px-3 py-2 font-normal"
                      placeholder="Ej. Fondo indexado global"
                    />
                  </label>
                  <label className="space-y-1 text-sm font-medium text-slate-700">
                    <span>Tipo</span>
                    <select
                      value={assetTypesByIsin[isin] ?? ''}
                      onChange={(event) => setAssetTypesByIsin((current) => ({ ...current, [isin]: event.target.value as AssetType | '' }))}
                      className="w-full rounded-lg border border-slate-300 px-3 py-2 font-normal"
                    >
                      <option value="" disabled>Selecciona un tipo</option>
                      {assetTypes.map((type) => <option key={type.value} value={type.value}>{type.label}</option>)}
                    </select>
                  </label>
                  <button
                    type="button"
                    disabled={!assetNames[isin]?.trim() || !assetTypesByIsin[isin] || creatingIsin !== null}
                    onClick={() => void onCreateAsset(isin)}
                    className="rounded-lg bg-slate-900 px-4 py-2 text-sm font-semibold text-white disabled:cursor-not-allowed disabled:opacity-40"
                  >
                    {creatingIsin === isin ? 'Creando…' : 'Crear activo'}
                  </button>
                </div>
              ))}
            </section>
          )}

          <section className="overflow-hidden rounded-2xl border border-slate-200 bg-white">
            <div className="flex flex-wrap items-center justify-between gap-3 border-b border-slate-100 p-5">
              <div>
                <h3 className="font-semibold text-slate-900">Vista previa</h3>
                <p className="mt-1 text-sm text-slate-500">Las filas repetidas del mismo archivo no se volverán a importar.</p>
              </div>
              <button
                type="button"
                disabled={importing || loading || preview.importableRows === 0}
                onClick={() => void onImport()}
                className="inline-flex items-center gap-2 rounded-lg bg-emerald-600 px-4 py-2 text-sm font-semibold text-white hover:bg-emerald-700 disabled:cursor-not-allowed disabled:opacity-40"
              >
                <Upload size={16} />
                Importar {preview.importableRows} órdenes
              </button>
            </div>
            <div className="overflow-x-auto">
              <table className="w-full min-w-[760px] text-left text-sm">
                <thead className="bg-slate-50 text-xs uppercase text-slate-500">
                  <tr>
                    <th className="px-5 py-3 font-medium">Fecha de orden</th>
                    <th className="px-5 py-3 font-medium">ISIN</th>
                    <th className="px-5 py-3 text-right font-medium">Importe estimado</th>
                    <th className="px-5 py-3 text-right font-medium">Participaciones</th>
                    <th className="px-5 py-3 font-medium">Resultado</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {preview.rows.map((row) => (
                    <tr key={row.rowNumber}>
                      <td className="px-5 py-3 text-slate-600">{row.orderDate || '—'}</td>
                      <td className="px-5 py-3 font-mono text-xs text-slate-700">{row.isin || '—'}</td>
                      <td className="px-5 py-3 text-right tabular-nums text-slate-700">{formatAmount(row.estimatedAmount)}</td>
                      <td className="px-5 py-3 text-right tabular-nums text-slate-700">{row.quantity ?? '—'}</td>
                      <td className="px-5 py-3">
                        <span className={`inline-flex rounded-full px-2.5 py-1 text-xs font-medium ${row.importable ? 'bg-emerald-50 text-emerald-700' : 'bg-slate-100 text-slate-600'}`}>
                          {row.importable ? `Importar · ${row.assetName}` : row.alreadyImported ? 'Ya importada' : row.message ?? row.status}
                        </span>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </section>
        </>
      )}
    </div>
  )
}

function TradeRepublicImportPanel() {
  const [file, setFile] = useState<File | null>(null)
  const [preview, setPreview] = useState<TradeRepublicImportPreview | null>(null)
  const [loading, setLoading] = useState(false)
  const [importing, setImporting] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [notice, setNotice] = useState<string | null>(null)

  async function loadPreview(selectedFile: File) {
    setLoading(true)
    setError(null)
    setNotice(null)
    try {
      setPreview(await previewTradeRepublicPurchases(selectedFile))
    } catch (previewError) {
      setPreview(null)
      setError(getImportErrorMessage(previewError))
    } finally {
      setLoading(false)
    }
  }

  async function onFileSelected(selectedFile?: File) {
    if (!selectedFile) return
    if (!selectedFile.name.toLowerCase().endsWith('.csv')) {
      setError('Selecciona un archivo CSV de Trade Republic.')
      return
    }
    setFile(selectedFile)
    await loadPreview(selectedFile)
  }

  async function onImport() {
    if (!file || !preview || preview.importableRows === 0) return
    setImporting(true)
    setError(null)
    setNotice(null)
    try {
      const result = await importTradeRepublicPurchases(file)
      await loadPreview(file)
      setNotice(`Importadas ${result.importedRows} compras. Creados ${result.createdAssets} activos. Omitidas ${result.skippedRows} filas.`)
    } catch (importError) {
      setError(getImportErrorMessage(importError))
    } finally {
      setImporting(false)
    }
  }

  const newAssets = preview
    ? new Set(preview.rows.filter((row) => row.importable && !row.assetExists).map((row) => row.identifier)).size
    : 0

  return (
    <div className="space-y-6">
      <label className="block cursor-pointer rounded-2xl border-2 border-dashed border-slate-300 bg-white p-10 text-center transition hover:border-emerald-400">
        <FileUp className="mx-auto text-emerald-500" size={40} />
        <h3 className="mt-4 font-semibold text-slate-800">
          {file ? file.name : 'Selecciona el CSV de Trade Republic'}
        </h3>
        <p className="mt-2 text-sm text-slate-500">
          Se revisarán las compras de Bitcoin y oro físico. Los movimientos de tarjeta y cuenta no se importarán.
        </p>
        <input
          type="file"
          accept=".csv,text/csv"
          className="sr-only"
          onChange={(event) => void onFileSelected(event.target.files?.[0])}
        />
      </label>

      {(loading || importing) && (
        <p className="flex items-center gap-2 text-sm text-slate-500">
          <LoaderCircle className="animate-spin" size={16} />
          {loading ? 'Analizando el CSV…' : 'Importando compras…'}
        </p>
      )}

      {error && (
        <div role="alert" className="flex items-start gap-3 rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-800">
          <AlertCircle className="mt-0.5 shrink-0" size={18} />
          <span>{error}</span>
        </div>
      )}

      {notice && (
        <div role="status" className="flex items-start gap-3 rounded-xl border border-emerald-200 bg-emerald-50 p-4 text-sm text-emerald-800">
          <Check className="mt-0.5 shrink-0" size={18} />
          <span>{notice}</span>
        </div>
      )}

      {preview && (
        <>
          <section className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
            <Summary label="Filas en el archivo" value={preview.sourceRows} />
            <Summary label="Compras BTC y oro detectadas" value={preview.purchaseRows} />
            <Summary label="Listas para importar" value={preview.importableRows} />
            <Summary label="Ya importadas" value={preview.alreadyImportedRows} />
          </section>

          <div className="space-y-2 rounded-xl border border-amber-200 bg-amber-50 p-4 text-sm text-amber-900">
            <p>Se importarán compras reales con precio y unidades del CSV. Los importes totales se calcularán con precio, unidades, comisiones e impuestos por separado.</p>
            <p>Se omiten {preview.savebackRowsSkipped} Saveback porque este archivo no incluye las unidades ni el precio ejecutado; también se omiten {preview.migrationRowsSkipped} movimientos de migración y {preview.otherRowsSkipped} filas fuera del alcance (otros activos o movimientos de cuenta).</p>
            {newAssets > 0 && <p>Al confirmar, se crearán {newAssets} activos con los nombres e identificadores del archivo.</p>}
          </div>

          <section className="overflow-hidden rounded-2xl border border-slate-200 bg-white">
            <div className="flex flex-wrap items-center justify-between gap-3 border-b border-slate-100 p-5">
              <div>
                <h3 className="font-semibold text-slate-900">Vista previa de compras</h3>
                <p className="mt-1 text-sm text-slate-500">El identificador de Trade Republic evita duplicar operaciones al volver a subir la exportación.</p>
              </div>
              <button
                type="button"
                disabled={importing || loading || preview.importableRows === 0}
                onClick={() => void onImport()}
                className="inline-flex items-center gap-2 rounded-lg bg-emerald-600 px-4 py-2 text-sm font-semibold text-white hover:bg-emerald-700 disabled:cursor-not-allowed disabled:opacity-40"
              >
                <Upload size={16} />
                Importar {preview.importableRows} compras
              </button>
            </div>
            <div className="overflow-x-auto">
              <table className="w-full min-w-[950px] text-left text-sm">
                <thead className="bg-slate-50 text-xs uppercase text-slate-500">
                  <tr>
                    <th className="px-4 py-3 font-medium">Fecha y hora</th>
                    <th className="px-4 py-3 font-medium">Activo</th>
                    <th className="px-4 py-3 font-medium">Símbolo / ISIN</th>
                    <th className="px-4 py-3 text-right font-medium">Unidades</th>
                    <th className="px-4 py-3 text-right font-medium">Precio</th>
                    <th className="px-4 py-3 text-right font-medium">Coste total</th>
                    <th className="px-4 py-3 font-medium">Resultado</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {preview.rows.map((row) => (
                    <tr key={row.rowNumber}>
                      <td className="whitespace-nowrap px-4 py-3 text-slate-600">{row.dateTime.replace('T', ' ')}</td>
                      <td className="px-4 py-3 font-medium text-slate-800">{row.name || '—'}</td>
                      <td className="px-4 py-3 font-mono text-xs text-slate-600">{row.identifier || '—'}</td>
                      <td className="px-4 py-3 text-right tabular-nums text-slate-700">{row.quantity ?? '—'}</td>
                      <td className="px-4 py-3 text-right tabular-nums text-slate-700">{row.unitPrice ?? '—'} €</td>
                      <td className="px-4 py-3 text-right tabular-nums text-slate-700">{row.totalAmount ?? '—'} €</td>
                      <td className="px-4 py-3">
                        <span className={`inline-flex rounded-full px-2.5 py-1 text-xs font-medium ${row.importable ? 'bg-emerald-50 text-emerald-700' : 'bg-slate-100 text-slate-600'}`}>
                          {row.importable ? (row.assetExists ? 'Importar' : 'Crear activo e importar') : row.message ?? 'Omitida'}
                        </span>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </section>
        </>
      )}
    </div>
  )
}

export default function Import() {
  const [source, setSource] = useState<'MYINVESTOR' | 'TRADE_REPUBLIC'>('MYINVESTOR')

  return (
    <main className="space-y-6 p-8">
      <div>
        <h2 className="text-xl font-bold text-slate-900">Importar operaciones</h2>
        <p className="mt-1 text-sm text-slate-500">Selecciona la exportación del broker para previsualizar sus datos.</p>
      </div>
      <label className="block max-w-sm space-y-1 text-sm font-medium text-slate-700">
        <span>Origen de datos</span>
        <select
          value={source}
          onChange={(event) => setSource(event.target.value as 'MYINVESTOR' | 'TRADE_REPUBLIC')}
          className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2"
        >
          <option value="MYINVESTOR">MyInvestor · órdenes de fondos</option>
          <option value="TRADE_REPUBLIC">Trade Republic · compras BTC y oro</option>
        </select>
      </label>
      {source === 'MYINVESTOR' ? <MyInvestorImportPanel /> : <TradeRepublicImportPanel />}
    </main>
  )
}

function Summary({ label, value }: { label: string; value: number }) {
  return (
    <div className="rounded-xl border border-slate-200 bg-white p-5">
      <p className="text-sm text-slate-500">{label}</p>
      <p className="mt-2 text-2xl font-bold text-slate-900">{value}</p>
    </div>
  )
}
