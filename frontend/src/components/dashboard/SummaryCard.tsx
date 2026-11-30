import type { ReactNode } from 'react'

interface SummaryCardProps {
  title: string
  value: string
  description: string
  icon: ReactNode
}

export default function SummaryCard({
  title,
  value,
  description,
  icon,
}: SummaryCardProps) {
  return (
    <div className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
      <div className="flex items-center justify-between">
        <p className="text-sm font-medium text-slate-500">{title}</p>
        <div className="rounded-xl bg-slate-100 p-2 text-slate-600">
          {icon}
        </div>
      </div>

      <h3 className="mt-5 text-2xl font-bold tracking-tight text-slate-900">
        {value}
      </h3>

      <p className="mt-3 text-sm text-slate-400">{description}</p>
    </div>
  )
}
