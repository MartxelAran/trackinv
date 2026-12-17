import { useState } from 'react'
import { CartesianGrid, Line, LineChart, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts'
import type { CurrencyWealth, WealthPoint } from '../../types/wealth'
import { wealthDate, wealthMoney } from '../../utils/wealthFormat'

export default function WealthChart({ data }: { data: CurrencyWealth }) {
  const { currency, history: points, change } = data
  const [showBreakdown, setShowBreakdown] = useState(false)
  const hasGaps = points.some(point => point.total === null)

  return <section aria-labelledby="wealth-history-title" className="surface space-y-4 p-4 sm:p-5">
    <div className="flex flex-wrap items-start justify-between gap-3">
      <div>
        <h2 id="wealth-history-title" className="font-semibold text-slate-900">Evolución del patrimonio</h2>
        <p className="mt-1 text-xs text-slate-500">Últimos 12 meses · los saldos se mantienen hasta la siguiente actualización.</p>
        {change && <p className="mt-2 text-sm text-slate-700">Cambio desde {wealthDate(change.from)}{' '}
          <strong className="tabular-nums">{change.amount > 0 ? '+' : ''}{wealthMoney(change.amount, currency)}</strong>
        </p>}
      </div>
      <label className="inline-flex min-h-9 items-center gap-2 text-sm text-slate-700">
        <input type="checkbox" checked={showBreakdown}
          onChange={event => setShowBreakdown(event.target.checked)} />
        Mostrar cuentas e inversiones
      </label>
    </div>
    {points.length < 2 ? <p className="rounded-xl bg-slate-50 p-4 text-sm text-slate-600">El gráfico aparecerá cuando haya más de un día de historial.</p>
      : <div className="h-[270px] min-w-0 sm:h-[320px]">
        <ResponsiveContainer width="100%" height="100%">
          <LineChart data={points} margin={{ top: 10, right: 12, bottom: 4, left: 0 }}>
            <CartesianGrid stroke="var(--chart-grid)" strokeDasharray="4 4" vertical={false} />
            <XAxis dataKey="date" tickLine={false} minTickGap={44} tick={{ fontSize: 10, fill: 'var(--chart-muted)' }}
              tickFormatter={(value: string) => value.slice(5).split('-').reverse().join('/')} />
            <YAxis width={67} tickLine={false} axisLine={false} tick={{ fontSize: 10, fill: 'var(--chart-muted)' }}
              tickFormatter={(value: number) => wealthMoney(value, currency, true)} />
            <Tooltip filterNull={false} cursor={{ stroke: 'var(--chart-muted)', strokeDasharray: '3 3' }}
              content={<WealthTooltip currency={currency} />} />
            <Line dataKey="total" name="Patrimonio" stroke="var(--chart-accent)" strokeWidth={2.5} dot={false}
              connectNulls={false} isAnimationActive={false} />
            {showBreakdown && <>
              <Line dataKey="cash" name="Cuentas" type="stepAfter" stroke="var(--wealth-cash)" strokeWidth={2}
                strokeDasharray="6 3" dot={false}
                connectNulls={false} isAnimationActive={false} />
              <Line dataKey="investments" name="Inversiones" stroke="var(--wealth-investments)" strokeWidth={2}
                strokeDasharray="2 3" dot={false}
                connectNulls={false} isAnimationActive={false} />
            </>}
          </LineChart>
        </ResponsiveContainer>
      </div>}
    <div className="flex flex-wrap gap-x-4 gap-y-1 text-xs font-medium">
      <span className="wealth-legend wealth-total inline-flex items-center gap-1.5">Patrimonio</span>
      {showBreakdown && <>
        <span className="wealth-legend wealth-cash inline-flex items-center gap-1.5">Cuentas</span>
        <span className="wealth-legend wealth-investments inline-flex items-center gap-1.5">Inversiones</span>
      </>}
    </div>
    {hasGaps && <p className="rounded-xl bg-amber-50 p-3 text-xs leading-5 text-amber-900">El total queda en blanco en los días con cuentas sin saldo registrado o inversiones sin valorar.</p>}
  </section>
}

function WealthTooltip({ active, payload, currency }: {
  active?: boolean; payload?: { payload?: WealthPoint }[]; currency: string
}) {
  const point = payload?.[0]?.payload
  if (!active || !point) return null
  return <div className="max-w-60 rounded-xl border border-slate-200 bg-white p-3 text-xs text-slate-900 shadow-lg">
    <p className="font-semibold text-slate-900">{wealthDate(point.date)}</p>
    <dl className="mt-2 grid grid-cols-[auto_1fr] gap-x-3 gap-y-1">
      <dt>Patrimonio</dt><dd className="text-right font-semibold">{wealthMoney(point.total, currency)}</dd>
      <dt>Cuentas</dt><dd className="text-right">{wealthMoney(point.cash, currency)}</dd>
      <dt>Inversiones</dt><dd className="text-right">{wealthMoney(point.investments, currency)}</dd>
    </dl>
    <div className="mt-2 space-y-1 border-t border-slate-100 pt-2 text-slate-600">
      <p className="break-words">{point.updatedAccounts.length ? 'Saldos actualizados ese día' : 'Sin actualizaciones de saldo ese día'}</p>
      {!!point.updatedAccounts.length && <ul className="list-disc space-y-0.5 break-words pl-4">
        {point.updatedAccounts.map((account, index) => <li key={index}>{account.name} · {account.institution}</li>)}
      </ul>}
      {point.oldestBalanceDate && <p>Saldo más antiguo · {wealthDate(point.oldestBalanceDate)}</p>}
      {point.missingAccounts > 0 && <p className="text-amber-800">Cuentas sin saldo · {point.missingAccounts}</p>}
      {point.unvaluedPositions > 0 && <p className="text-amber-800">Posiciones sin valorar · {point.unvaluedPositions}</p>}
    </div>
  </div>
}
