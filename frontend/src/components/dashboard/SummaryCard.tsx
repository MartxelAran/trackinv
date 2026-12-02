import type { ReactNode } from 'react'

interface SummaryCardProps {
  title: string
  value: string
  description: string
  icon: ReactNode
  compact?: boolean
}

export default function SummaryCard({
  title,
  value,
  description,
  icon,
  compact = false,
}: SummaryCardProps) {
  if (compact) return <div className="surface flex min-w-0 items-center gap-3 px-3 py-2.5" title={description}><span className="shrink-0 rounded-xl bg-slate-50 p-2 text-emerald-700">{icon}</span><div className="min-w-0"><p className="truncate text-[10px] text-slate-500">{title}</p><p className="text-[22px] font-semibold leading-tight tracking-tight tabular-nums text-slate-900">{value}</p></div></div>
  return (
    <div className="surface p-5">
      <div className="flex items-center justify-between">
        <p className="text-xs font-medium text-slate-500">{title}</p>
        <div className="rounded-xl bg-slate-50 p-2 text-emerald-700">
          {icon}
        </div>
      </div>

      <h3 className="mt-2 text-[30px] font-semibold tracking-[-0.05em] text-slate-900">
        {value}
      </h3>

      <p className="mt-1 text-[11px] leading-5 text-slate-500">{description}</p>
    </div>
  )
}
