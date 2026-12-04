import { afterEach, describe, expect, it, vi } from 'vitest'
import { api, ApiError } from './api'
import { mockApi, problem } from '@/test/utils'

afterEach(() => {
  vi.unstubAllGlobals()
  document.cookie = 'XSRF-TOKEN=; expires=Thu, 01 Jan 1970 00:00:00 GMT; path=/'
})

describe('api client', () => {
  it('sends the CSRF cookie value as X-XSRF-TOKEN on state-changing requests only', async () => {
    document.cookie = 'XSRF-TOKEN=abc123; path=/'
    const { calls } = mockApi({
      'POST /api/notifications/read-all': { updated: 2 },
      'GET /api/notifications/unread-count': { count: 0 },
    })
    await api.notifications.markAllRead()
    await api.notifications.unreadCount()
    expect(calls[0]!.headers['X-XSRF-TOKEN']).toBe('abc123')
    expect(calls[1]!.headers['X-XSRF-TOKEN']).toBeUndefined()
  })

  it('fetches a CSRF token first when the cookie is missing', async () => {
    const { calls } = mockApi({
      'GET /api/auth/csrf': () => {
        document.cookie = 'XSRF-TOKEN=fresh; path=/'
        return { headerName: 'X-XSRF-TOKEN', token: 'masked' }
      },
      'POST /api/notifications/read-all': { updated: 0 },
    })
    await api.notifications.markAllRead()
    expect(calls.map((c) => `${c.method} ${c.url}`)).toEqual(['GET /api/auth/csrf', 'POST /api/notifications/read-all'])
    expect(calls[1]!.headers['X-XSRF-TOKEN']).toBe('fresh')
  })

  it('retries exactly once when the server reports a stale CSRF token', async () => {
    document.cookie = 'XSRF-TOKEN=old; path=/'
    let attempts = 0
    mockApi({
      'POST /api/notifications/read-all': () => {
        attempts++
        if (attempts === 1) {
          document.cookie = 'XSRF-TOKEN=rotated; path=/'
          return problem(403, 'CSRF_INVALID', 'expired')
        }
        return { updated: 1 }
      },
    })
    await expect(api.notifications.markAllRead()).resolves.toEqual({ updated: 1 })
    expect(attempts).toBe(2)
  })

  it('turns problem details into ApiError with code and field errors', async () => {
    document.cookie = 'XSRF-TOKEN=t; path=/'
    mockApi({
      'POST /api/auth/register': problem(400, 'VALIDATION_FAILED', 'Some fields are invalid', [
        { field: 'email', message: 'Enter a valid email address' },
      ]),
    })
    const error = await api.auth.register('A B', 'bad', 'password1').catch((e: unknown) => e)
    expect(error).toBeInstanceOf(ApiError)
    expect(error).toMatchObject({ status: 400, code: 'VALIDATION_FAILED', fieldErrors: [{ field: 'email' }] })
  })

  it('reports network failures with a friendly message', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('Failed to fetch')))
    await expect(api.meta.stats()).rejects.toMatchObject({ code: 'NETWORK_ERROR' })
  })

  it('encodes repeated query parameters and skips empty ones', async () => {
    const { calls } = mockApi({ 'GET /api/reports': { content: [], page: 0, size: 12, totalElements: 0, totalPages: 0 } })
    await api.reports.search({ q: 'blue bag', category: ['BAGS', 'WALLETS'], location: '', page: 0 })
    expect(calls[0]!.url).toBe('/api/reports?q=blue+bag&category=BAGS&category=WALLETS&page=0')
  })
})
