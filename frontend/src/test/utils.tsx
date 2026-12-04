import type { ReactElement } from 'react'
import { render } from '@testing-library/react'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { vi } from 'vitest'
import { AuthProvider } from '@/lib/auth'
import type { User } from '@/lib/types'

export const alice: User = { id: 1, email: 'alice@example.test', displayName: 'Alice Thomas', role: 'USER' }
export const admin: User = { id: 9, email: 'mod@example.test', displayName: 'Campus Moderator', role: 'ADMIN' }

type Handler = (init: RequestInit & { url: string }) => unknown | Response | Promise<unknown>

/**
 * Replaces global fetch with a small router: keys are "METHOD /path" (query string ignored).
 * Unmatched requests fail the test loudly rather than hanging.
 */
export function mockApi(routes: Record<string, Handler | unknown>, user: User | null = alice) {
  const calls: { method: string; url: string; body: unknown; headers: Record<string, string> }[] = []
  const table: Record<string, Handler | unknown> = {
    'GET /api/auth/session': { authenticated: !!user, user },
    'GET /api/meta/config': { demoReadOnly: false, demoAccounts: false },
    'GET /api/notifications/unread-count': { count: 0 },
    ...routes,
  }
  const fetchMock = vi.fn(async (input: RequestInfo | URL, init: RequestInit = {}) => {
    const url = typeof input === 'string' ? input : input.toString()
    const method = (init.method ?? 'GET').toUpperCase()
    const path = url.split('?')[0]
    const body = typeof init.body === 'string' ? JSON.parse(init.body) : init.body
    calls.push({ method, url, body, headers: (init.headers ?? {}) as Record<string, string> })
    const key = `${method} ${path}`
    if (!(key in table)) throw new Error(`Unmocked request: ${key}`)
    const entry = table[key]
    const result = typeof entry === 'function' ? await (entry as Handler)({ ...init, url }) : entry
    if (result instanceof Response) return result
    return new Response(result === undefined ? null : JSON.stringify(result), {
      status: result === undefined ? 204 : 200,
      headers: { 'Content-Type': 'application/json' },
    })
  })
  vi.stubGlobal('fetch', fetchMock)
  return { fetchMock, calls }
}

export function problem(status: number, code: string, detail: string, errors?: { field: string; message: string }[]) {
  return new Response(JSON.stringify({ status, code, detail, errors }), {
    status,
    headers: { 'Content-Type': 'application/problem+json' },
  })
}

function LocationProbe() {
  const { pathname, search } = useLocation()
  return <p data-testid="location">{pathname + search}</p>
}

export function renderAt(ui: ReactElement, { route = '/', path = '/' }: { route?: string; path?: string } = {}) {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false }, mutations: { retry: false } } })
  return render(
    <QueryClientProvider client={queryClient}>
      <AuthProvider>
        <MemoryRouter initialEntries={[route]}>
          <Routes>
            <Route path={path} element={ui} />
            <Route path="*" element={<LocationProbe />} />
          </Routes>
        </MemoryRouter>
      </AuthProvider>
    </QueryClientProvider>,
  )
}
