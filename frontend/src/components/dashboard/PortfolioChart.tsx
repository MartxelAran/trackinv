import {
  AreaChart,
  Area,
  XAxis,
  YAxis,
  CartesianGrid,
  Tooltip,
  ResponsiveContainer,
} from 'recharts'

const data = [
  { month: 'Ene', value: 8200 },
  { month: 'Feb', value: 8500 },
  { month: 'Mar', value: 8300 },
  { month: 'Abr', value: 9100 },
  { month: 'May', value: 9400 },
  { month: 'Jun', value: 9800 },
  { month: 'Jul', value: 10200 },
  { month: 'Ago', value: 10800 },
  { month: 'Sep', value: 10600 },
  { month: 'Oct', value: 11400 },
  { month: 'Nov', value: 12100 },
  { month: 'Dic', value: 12850 },
]

export default function PortfolioChart() {
  return (
    <div className="h-80 w-full">
      <ResponsiveContainer width="100%" height="100%">
        <AreaChart data={data} margin={{ top: 10, right: 10, left: 0, bottom: 0 }}>
          <defs>
            <linearGradient id="portfolioGradient" x1="0" y1="0" x2="0" y2="1">
              <stop offset="0%" stopColor="#10b981" stopOpacity={0.25} />
              <stop offset="95%" stopColor="#10b981" stopOpacity={0} />
            </linearGradient>
          </defs>

          <CartesianGrid strokeDasharray="3 3" vertical={false} stroke="#e2e8f0" />

          <XAxis
            dataKey="month"
            axisLine={false}
            tickLine={false}
            tick={{ fill: '#94a3b8', fontSize: 12 }}
          />

          <YAxis
            axisLine={false}
            tickLine={false}
            tick={{ fill: '#94a3b8', fontSize: 12 }}
            tickFormatter={(value) => `${(value / 1000).toFixed(0)}k €`}
            width={55}
          />

          <Tooltip
            formatter={(value) => [
              `${Number(value).toLocaleString('es-ES')} €`,
              'Valor',
            ]}
            contentStyle={{
              borderRadius: '12px',
              border: '1px solid #e2e8f0',
            }}
          />

          <Area
            type="monotone"
            dataKey="value"
            stroke="#10b981"
            strokeWidth={3}
            fill="url(#portfolioGradient)"
          />
        </AreaChart>
      </ResponsiveContainer>
    </div>
  )
}