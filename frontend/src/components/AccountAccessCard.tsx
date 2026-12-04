import type { ReactNode } from 'react'
import Brand from './layout/Brand'

export default function AccountAccessCard({ children }: { children: ReactNode }) {
  return <main className="flex min-h-dvh items-center justify-center bg-slate-50 p-5"><section className="w-full max-w-md rounded-2xl border border-slate-200 bg-white p-6 sm:p-8"><Brand tagline={false} />{children}</section></main>
}
