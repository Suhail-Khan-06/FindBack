import { expect, test } from '@playwright/test'
import { register } from './helpers'

test('protected pages redirect anonymous visitors to sign in', async ({ page }) => {
  await page.goto('/dashboard')
  await expect(page).toHaveURL(/\/login\?next=%2Fdashboard$/)
})

test('session and CSRF cookies are set with the right flags', async ({ browser }) => {
  const page = await register(browser, 'Cora Cookie')
  const cookies = await page.context().cookies()
  const session = cookies.find((c) => c.name === 'FINDBACK_SESSION')
  const csrf = cookies.find((c) => c.name === 'XSRF-TOKEN')
  expect(session?.httpOnly).toBe(true)
  expect(session?.sameSite).toBe('Lax')
  expect(csrf?.httpOnly).toBe(false) // readable by the app so it can echo it in X-XSRF-TOKEN
})

test('state-changing API calls without a CSRF token are rejected', async ({ browser }) => {
  const page = await register(browser, 'Cyd Csrf')
  const status = await page.evaluate(async () =>
    (await fetch('/api/notifications/read-all', { method: 'POST', credentials: 'same-origin' })).status)
  expect(status).toBe(403)
})

test('regular users cannot reach moderation, in the UI or the API', async ({ browser }) => {
  const page = await register(browser, 'Una User')
  await page.goto('/admin')
  await expect(page).toHaveURL(/\/dashboard$/)
  const status = await page.evaluate(async () => (await fetch('/api/admin/stats')).status)
  expect(status).toBe(403)
})

test('responses carry security headers', async ({ request }) => {
  const response = await request.get('/')
  const headers = response.headers()
  expect(headers['content-security-policy']).toContain("default-src 'self'")
  expect(headers['x-frame-options']).toBe('DENY')
  expect(headers['x-content-type-options']).toBe('nosniff')
})
