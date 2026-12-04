import { lazy, Suspense } from 'react'
import { BrowserRouter, Route, Routes } from 'react-router'
import { QueryClientProvider } from '@tanstack/react-query'
import { AppLayout } from '@/components/AppLayout'
import { FullPageSpinner, RequireAuth } from '@/components/RequireAuth'
import { Toaster } from '@/components/ui/sonner'
import { AuthProvider } from '@/lib/auth'
import { createQueryClient } from '@/lib/query'
import { LandingPage } from '@/pages/LandingPage'
import { BrowsePage } from '@/pages/BrowsePage'
import { NotFoundPage } from '@/pages/NotFoundPage'

const ItemDetailPage = lazy(() => import('@/pages/ItemDetailPage').then((m) => ({ default: m.ItemDetailPage })))
const LoginPage = lazy(() => import('@/pages/AuthPages').then((m) => ({ default: m.LoginPage })))
const RegisterPage = lazy(() => import('@/pages/AuthPages').then((m) => ({ default: m.RegisterPage })))

// Signed-in areas are split into their own chunks so the public pages load fast.
const ReportFormPage = lazy(() => import('@/pages/ReportFormPage'))
const ReportChooserPage = lazy(() => import('@/pages/ReportChooserPage'))
const MatchesPage = lazy(() => import('@/pages/MatchesPage'))
const SubmitClaimPage = lazy(() => import('@/pages/SubmitClaimPage'))
const ClaimPage = lazy(() => import('@/pages/ClaimPage'))
const DashboardPage = lazy(() => import('@/pages/DashboardPage'))
const InboxPage = lazy(() => import('@/pages/InboxPage'))
const HistoryPage = lazy(() => import('@/pages/HistoryPage'))
const AdminPage = lazy(() => import('@/pages/AdminPage'))
const DemoTourPage = lazy(() => import('@/pages/DemoTourPage'))

const queryClient = createQueryClient()

function Lazy({ children }: { children: React.ReactNode }) {
  return <Suspense fallback={<FullPageSpinner />}>{children}</Suspense>
}

function Private({ children, admin }: { children: React.ReactNode; admin?: boolean }) {
  return (
    <RequireAuth admin={admin}>
      <Suspense fallback={<FullPageSpinner />}>{children}</Suspense>
    </RequireAuth>
  )
}

export function AppRoutes() {
  return (
    <Routes>
      <Route element={<AppLayout />}>
        <Route index element={<LandingPage />} />
        <Route path="login" element={<Lazy><LoginPage /></Lazy>} />
        <Route path="register" element={<Lazy><RegisterPage /></Lazy>} />
        <Route path="browse" element={<BrowsePage />} />
        <Route path="items/:id" element={<Lazy><ItemDetailPage /></Lazy>} />
        <Route path="report" element={<Private><ReportChooserPage /></Private>} />
        <Route path="report/lost" element={<Private><ReportFormPage type="LOST" /></Private>} />
        <Route path="report/found" element={<Private><ReportFormPage type="FOUND" /></Private>} />
        <Route path="items/:id/edit" element={<Private><ReportFormPage /></Private>} />
        <Route path="items/:id/matches" element={<Private><MatchesPage /></Private>} />
        <Route path="items/:id/claim" element={<Private><SubmitClaimPage /></Private>} />
        <Route path="claims/:id" element={<Private><ClaimPage /></Private>} />
        <Route path="dashboard" element={<Private><DashboardPage /></Private>} />
        <Route path="inbox" element={<Private><InboxPage /></Private>} />
        <Route path="history" element={<Private><HistoryPage /></Private>} />
        <Route path="admin" element={<Private admin><AdminPage /></Private>} />
        <Route path="demo" element={<Lazy><DemoTourPage /></Lazy>} />
        <Route path="*" element={<NotFoundPage />} />
      </Route>
    </Routes>
  )
}

export function App() {
  return (
    <QueryClientProvider client={queryClient}>
      <AuthProvider>
        <BrowserRouter>
          <AppRoutes />
        </BrowserRouter>
        <Toaster />
      </AuthProvider>
    </QueryClientProvider>
  )
}
