import CalendarField from '../CalendarField'
import { useId, useMemo, useState } from 'react'
import { CartesianGrid, ComposedChart, Line, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts'
import MarketChartRange from './MarketChartRange'
import type { InvestmentTransaction } from '../../types/portfolio'

type PricePoint = { date: string; close: number }
type TradeMarker = {
  tradeDate: string
  type: 'BUY' | 'SELL'
  quantity: number | null
  unitPrice: number | null
  estimated: boolean
  dateIsOrderDate: boolean
}
type ChartPoint = PricePoint & {
  buyMarker: number | null
  sellMarker: number | null
  trades: TradeMarker[]
}

export default function MarketPriceChart({
  prices,
  transactions,
  currency,
  sourceCurrency,
  marketName,
  exchange,
  latestDate,
  latestClose,
  dailyChange,
  dailyChangePercent,
  transactionCurrency,
  symbol,
  showTrades = true,
  chartFirst = false,
}: {
  prices: PricePoint[]
  transactions: InvestmentTransaction[]
  currency: string
  sourceCurrency: string
  marketName: string
  exchange: string
  latestDate: string | null
  latestClose: number | null
  dailyChange: number | null
  dailyChangePercent: number | null
  transactionCurrency: string
  symbol: string
  showTrades?: boolean
  chartFirst?: boolean
}) {
  const sortedPrices = useMemo(() => [...prices].sort((a, b) => a.date.localeCompare(b.date)), [prices])
  const [fromDate, setFromDate] = useState('')
  const [toDate, setToDate] = useState('')
  const rangeHelpId = useId()
  const chartPoints = useMemo(() => buildChartPoints(sortedPrices, transactions), [sortedPrices, transactions])
  const invalidRange = Boolean(fromDate && toDate && fromDate > toDate)
  const visiblePoints = useMemo(() => invalidRange ? [] : chartPoints.filter((point) =>
    (!fromDate || point.date >= fromDate) && (!toDate || point.date <= toDate)), [chartPoints, fromDate, invalidRange, toDate])
  const visibleTrades = visiblePoints.flatMap((point) => point.trades)
  const buyCount = visibleTrades.filter((trade) => trade.type === 'BUY').length
  const sellCount = visibleTrades.filter((trade) => trade.type === 'SELL').length

  function selectPeriod(months: number | null) {
    if (months === null || sortedPrices.length === 0) {
      setFromDate('')
      setToDate('')
      return
    }
    const latest = new Date(`${sortedPrices[sortedPrices.length - 1].date}T12:00:00`)
    const from = new Date(latest)
    from.setMonth(from.getMonth() - months)
    setFromDate(from.toISOString().slice(0, 10))
    setToDate(latest.toISOString().slice(0, 10))
  }

  const quoteSummary = (
    <div className="grid gap-3 rounded-xl border border-slate-200 bg-white sm:grid-cols-3">
      <div className="p-4">
        <p className="text-xs font-medium text-slate-500">Producto de referencia</p>
        <p className="mt-1 truncate font-semibold text-slate-900">{marketName || symbol}</p>
        <p className="mt-1 text-xs text-slate-500">{symbol}{exchange ? ` · ${exchange}` : ''} · origen {sourceCurrency}</p>
      </div>
      <div className="border-t border-slate-100 p-4 sm:border-l sm:border-t-0 sm:border-slate-100">
        <p className="text-xs font-medium text-slate-500">Último cierre · {latestDate ? formatDate(latestDate) : '—'}</p>
        <p className="mt-1 text-lg font-bold tabular-nums text-slate-900">{latestClose === null ? '—' : formatCurrency(latestClose, currency)}</p>
      </div>
      <div className="border-t border-slate-100 p-4 sm:border-l sm:border-t-0 sm:border-slate-100">
        <p className="text-xs font-medium text-slate-500">Variación diaria</p>
        <p className={`mt-1 text-lg font-bold tabular-nums ${dailyChange === null ? 'text-slate-500' : dailyChange >= 0 ? 'text-emerald-700' : 'text-rose-700'}`}>
          {dailyChange === null ? '—' : `${dailyChange >= 0 ? '+' : ''}${formatCurrency(dailyChange, currency)}`}
        </p>
        <p className="mt-0.5 text-xs text-slate-500">{dailyChangePercent === null ? 'Sin cierre previo' : `${dailyChangePercent >= 0 ? '+' : ''}${dailyChangePercent.toLocaleString('es-ES', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}% respecto al cierre anterior`}</p>
      </div>
    </div>
  )
  const dateFields = (
    <>
      <CalendarField label="Desde" labelClassName="text-xs font-medium text-slate-600" value={fromDate} max={toDate || undefined} onChange={value => setFromDate(value)} className="mt-1 block rounded-lg border border-slate-200 bg-white px-2.5 py-2 text-sm font-normal text-slate-700" />
      <CalendarField label="Hasta" labelClassName="text-xs font-medium text-slate-600" value={toDate} min={fromDate || undefined} onChange={value => setToDate(value)} className="mt-1 block rounded-lg border border-slate-200 bg-white px-2.5 py-2 text-sm font-normal text-slate-700" />
    </>
  )

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <p className="text-sm text-slate-600">Referencia de mercado: <span className="font-semibold text-slate-800">{symbol}</span> · cierres diarios en {currency}{sourceCurrency !== currency && <span className="text-slate-400"> (convertidos desde {sourceCurrency})</span>}</p>
        {showTrades && <div className="flex flex-wrap gap-x-4 gap-y-2 text-xs text-slate-600">
          <span className="flex items-center gap-1.5"><i aria-hidden="true" className="h-2 w-2 rounded-full bg-emerald-600" /> Compras ({buyCount})</span>
          <span className="flex items-center gap-1.5"><i aria-hidden="true" className="h-2.5 w-2.5 rounded-full border-2 border-rose-600" /> Ventas ({sellCount})</span>
        </div>}
      </div>

      {!chartFirst && quoteSummary}

      <div className="flex flex-wrap items-end gap-3 rounded-xl bg-slate-50 p-3">
        {!chartFirst && dateFields}
        <div className="flex flex-wrap gap-1.5 pb-0.5">
          {([['1M', 1], ['3M', 3], ['6M', 6], ['1A', 12], ['3A', 36], ['Todo', null]] as const).map(([label, months]) => (
            <button key={label} type="button" onClick={() => selectPeriod(months)} className="rounded-lg border border-slate-200 bg-white px-3 py-2 text-xs font-medium text-slate-600 transition hover:border-emerald-300 hover:text-emerald-700">{label}</button>
          ))}
          {(fromDate || toDate) && <button type="button" onClick={() => selectPeriod(null)} className="rounded-lg px-3 py-2 text-xs font-semibold text-emerald-700 hover:bg-emerald-50">Restablecer rango</button>}
        </div>
      </div>
      {invalidRange && <p role="alert" className="text-sm text-rose-700">La fecha inicial no puede ser posterior a la fecha final.</p>}
      <div id={rangeHelpId} className="flex flex-wrap justify-between gap-2 text-xs text-slate-500"><p>Arrastra para ampliar un intervalo. Doble clic para restablecer. Escape cancela la selección.</p><p role="status">{!invalidRange && (fromDate || toDate) ? `${fromDate ? formatDate(fromDate) : 'Inicio'} — ${toDate ? formatDate(toDate) : 'Último cierre'}` : 'Histórico completo'}</p></div>

      {!invalidRange && visiblePoints.length === 0 ? (
        <p className="rounded-xl border border-slate-200 p-8 text-center text-sm text-slate-500">No hay cotizaciones en el rango seleccionado.</p>
      ) : !invalidRange && (
        <MarketChartRange points={visiblePoints} descriptionId={rangeHelpId} onSelect={(from, to) => { setFromDate(from); setToDate(to) }} onReset={() => selectPeriod(null)}>
          <ResponsiveContainer width="100%" height="100%">
            <ComposedChart data={visiblePoints} margin={{ top: 12, right: 18, left: 6, bottom: 4 }}>
              <CartesianGrid stroke="var(--chart-grid)" strokeDasharray="4 4" vertical={false} />
              <XAxis dataKey="date" tick={{ fontSize: 11, fill: 'var(--chart-muted)' }} tickFormatter={formatShortDate} minTickGap={36} axisLine={{ stroke: 'var(--chart-grid)' }} tickLine={false} />
              <YAxis width={82} tick={{ fontSize: 11, fill: 'var(--chart-muted)' }} tickFormatter={(value: number) => formatCompactCurrency(value, currency)} domain={['auto', 'auto']} axisLine={false} tickLine={false} />
              <Tooltip content={<MarketTooltip currency={currency} transactionCurrency={transactionCurrency} />} />
              <Line type="monotone" dataKey="close" name="Cotización" stroke="var(--chart-line)" strokeWidth={2.5} dot={false} activeDot={{ r: 4, fill: 'var(--chart-accent)' }} isAnimationActive={false} />
              {showTrades && <Line type="linear" dataKey="buyMarker" name="Compra" stroke="transparent" strokeWidth={0} dot={<TradeDot direction="BUY" />} activeDot={<TradeDot direction="BUY" active />} isAnimationActive={false} />}
              {showTrades && <Line type="linear" dataKey="sellMarker" name="Venta" stroke="transparent" strokeWidth={0} dot={<TradeDot direction="SELL" />} activeDot={<TradeDot direction="SELL" active />} isAnimationActive={false} />}
            </ComposedChart>
          </ResponsiveContainer>
        </MarketChartRange>
      )}

      {chartFirst && <div className="flex flex-wrap gap-3">{dateFields}</div>}
      {chartFirst && quoteSummary}

      <p className="text-xs leading-5 text-slate-500">
        {showTrades ? 'Los círculos marcan tus compras y ventas sobre el cierre de la referencia. Pasa el ratón para ver las operaciones de cada fecha. En días sin cotización se usa el cierre anterior disponible. El precio unitario original aparece en el detalle y no es directamente comparable si elegiste un producto distinto. También puedes elegir el intervalo con los campos de fecha.' : 'Producto en seguimiento: consultar esta curva no crea activos ni operaciones en tu cartera. Los precios son cierres diarios del proveedor, en la divisa indicada.'}
      </p>
    </div>
  )
}

function TradeDot({ cx, cy, direction, active = false }: {
  cx?: number
  cy?: number
  direction: 'BUY' | 'SELL'
  active?: boolean
}) {
  if (cx === undefined || cy === undefined) return null
  const color = direction === 'BUY' ? '#059669' : '#e11d48'
  const radius = direction === 'BUY' ? active ? 6 : 4 : active ? 9 : 7
  return <circle data-trade-marker={direction} cx={cx} cy={cy} r={radius} fill={direction === 'BUY' ? color : 'none'} stroke={direction === 'BUY' ? 'var(--app-surface)' : color} strokeWidth={2} />
}

function buildChartPoints(prices: PricePoint[], transactions: InvestmentTransaction[]): ChartPoint[] {
  const tradesByMarketDate = new Map<string, TradeMarker[]>()
  const relevantTransactions = transactions
    .filter((transaction) => (transaction.type === 'BUY' || transaction.type === 'SELL') && transaction.quantity !== null)
    .sort((left, right) => left.date.localeCompare(right.date) || left.time.localeCompare(right.time) || left.id - right.id)

  for (const transaction of relevantTransactions) {
    let low = 0
    let high = prices.length - 1
    let match = -1
    while (low <= high) {
      const middle = Math.floor((low + high) / 2)
      if (prices[middle].date <= transaction.date) {
        match = middle
        low = middle + 1
      } else high = middle - 1
    }
    if (match < 0) continue
    const marketDate = prices[match].date
    const markers = tradesByMarketDate.get(marketDate) ?? []
    markers.push({
      tradeDate: transaction.date,
      type: transaction.type as 'BUY' | 'SELL',
      quantity: transaction.quantity,
      unitPrice: transaction.unitPrice,
      estimated: transaction.totalAmountEstimated,
      dateIsOrderDate: transaction.dateIsOrderDate,
    })
    tradesByMarketDate.set(marketDate, markers)
  }

  return prices.map((price) => {
    const trades = tradesByMarketDate.get(price.date) ?? []
    return {
      ...price,
      buyMarker: trades.some((trade) => trade.type === 'BUY') ? price.close : null,
      sellMarker: trades.some((trade) => trade.type === 'SELL') ? price.close : null,
      trades,
    }
  })
}

function MarketTooltip({ active, payload, currency, transactionCurrency }: {
  active?: boolean
  payload?: { dataKey?: string; payload?: ChartPoint }[]
  label?: string
  currency: string
  transactionCurrency: string
}) {
  if (!active || !payload?.length) return null
  const point = payload.find((item) => item.dataKey === 'close')?.payload ?? payload[0].payload
  if (!point) return null

  return (
    <div className="max-w-xs rounded-xl border border-slate-200 bg-white p-3 text-xs shadow-xl">
      <p className="font-semibold text-slate-800">{formatDate(point.date)}</p>
      <p className="mt-1 text-slate-600">Cierre referencia: <span className="font-semibold text-slate-900">{formatCurrency(point.close, currency)}</span></p>
      {point.trades.map((trade, index) => (
        <div key={`${trade.tradeDate}-${trade.type}-${index}`} className="mt-2 border-t border-slate-100 pt-2 text-slate-600">
          <p className={`font-semibold ${trade.type === 'BUY' ? 'text-emerald-700' : 'text-rose-700'}`}>
            {trade.type === 'BUY' ? 'Compra' : 'Venta'} · {formatDate(trade.tradeDate)}
          </p>
          <p>{trade.quantity === null ? '—' : new Intl.NumberFormat('es-ES', { maximumFractionDigits: 8 }).format(trade.quantity)} unidades · precio operación {trade.unitPrice === null ? '—' : formatCurrency(trade.unitPrice, transactionCurrency)}</p>
          {trade.dateIsOrderDate && <p className="text-amber-700">Fecha de orden</p>}
          {trade.estimated && <p className="text-amber-700">Importe estimado</p>}
        </div>
      ))}
    </div>
  )
}

function formatDate(value: string) {
  const [year, month, day] = value.split('-')
  return `${day}/${month}/${year}`
}

function formatShortDate(value: string) {
  return `${value.slice(8, 10)}/${value.slice(5, 7)}/${value.slice(2, 4)}`
}

function formatCurrency(value: number, currency: string) {
  return new Intl.NumberFormat('es-ES', { style: 'currency', currency }).format(value)
}

function formatCompactCurrency(value: number, currency: string) {
  return new Intl.NumberFormat('es-ES', { style: 'currency', currency, notation: 'compact', maximumFractionDigits: 1 }).format(value)
}
