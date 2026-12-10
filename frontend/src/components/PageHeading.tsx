import type { ReactNode } from 'react'
export default function PageHeading({ title, description, eyebrow, children }: { title: string; description: string; eyebrow: string; children?: ReactNode }) {
  return <div data-tour-target="page-heading" className="flex flex-wrap items-end justify-between gap-4"><div className="min-w-0 max-w-full"><p className="section-eyebrow mb-2.5">{eyebrow}</p><h1 className="break-words text-[26px] font-semibold leading-tight tracking-[-0.045em] text-slate-900 sm:text-[32px]">{title}</h1><p className="mt-2 max-w-2xl text-sm leading-6 text-slate-500">{description}</p></div>{children && <div className="flex flex-wrap gap-2">{children}</div>}</div>
}
