
import { BrowserRouter, Navigate, Route, Routes, useLocation } from 'react-router-dom'

import MainLayout from './layouts/MainLayout'
import Login from './pages/Login'
import VerifyEmail from './pages/VerifyEmail'
import WorkspaceProvider from './contexts/WorkspaceProvider'
import { useWorkspace } from './contexts/WorkspaceContext'
import { LoaderCircle } from 'lucide-react'
import type { ReactNode } from 'react'
import { lazy } from 'react'

const Dashboard = lazy(() => import('./pages/Dashboard'))
const Security = lazy(() => import('./pages/Security'))
const Portfolio = lazy(() => import('./pages/Portfolio'))
const Transactions = lazy(() => import('./pages/Transactions'))
const Analysis = lazy(() => import('./pages/Analysis'))
const Import = lazy(() => import('./pages/Import'))
const Planning = lazy(() => import('./pages/Planning'))
const Contributions = lazy(() => import('./pages/Contributions'))
const MarketStatus = lazy(() => import('./pages/MarketStatus'))
const Evolution = lazy(() => import('./pages/Evolution'))
const Backup = lazy(() => import('./pages/Backup'))
const Watchlist = lazy(() => import('./pages/Watchlist'))
const Wealth = lazy(() => import('./pages/Wealth'))
const CashAccounts = lazy(() => import('./pages/CashAccounts'))

function WorkspaceGate({ children }: { children: ReactNode }) {
  const { loading, error, user, retry } = useWorkspace()
  const location = useLocation()
  if (location.pathname === '/verify-email') return <VerifyEmail />
  if (loading) return <main className="flex min-h-screen items-center justify-center gap-2 bg-slate-50 text-sm text-slate-500"><LoaderCircle size={19} className="animate-spin" />Cargando tu espacio…</main>
  if (error) return <main className="flex min-h-screen items-center justify-center bg-slate-50 p-6"><div role="alert" className="max-w-lg rounded-2xl border border-red-200 bg-white p-8"><h1 className="font-semibold text-slate-900">No se ha podido abrir Trackinv</h1><p className="mt-3 text-sm text-red-800">{error}</p><button type="button" onClick={retry} className="mt-5 rounded-lg bg-slate-900 px-4 py-2 text-sm text-white">Volver a intentar</button></div></main>
  return user ? children : <Login />
}

function App() {
  return (
    <WorkspaceProvider><BrowserRouter><WorkspaceGate>
      <Routes>
        <Route element={<MainLayout />}>
          <Route path="/" element={<Navigate to="/dashboard" replace />} />
          <Route path="/login" element={<Navigate to="/dashboard" replace />} />
          <Route path="/register" element={<Navigate to="/dashboard" replace />} />
          <Route path="/security" element={<Security />} />
          <Route path="/dashboard" element={<Dashboard />} />
          <Route path="/wealth" element={<Wealth />} />
          <Route path="/wealth/accounts" element={<CashAccounts />} />
          <Route path="/portfolio/:assetId?" element={<Portfolio />} />
          <Route path="/transactions" element={<Transactions />} />
          <Route path="/analysis" element={<Analysis />} />
          <Route path="/evolution" element={<Evolution />} />
          <Route path="/backup" element={<Backup />} />
          <Route path="/watchlist" element={<Watchlist />} />
          <Route path="/planning" element={<Planning />} />
          <Route path="/contributions" element={<Contributions />} />
          <Route path="/market-status" element={<MarketStatus />} />
          <Route path="/import" element={<Import />} />
        </Route>
      </Routes>
    </WorkspaceGate></BrowserRouter></WorkspaceProvider>
  )
}

export default App
