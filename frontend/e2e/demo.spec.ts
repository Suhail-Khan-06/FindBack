import { expect, test } from '@playwright/test'

test('the guided tour signs in as each demo person and opens the right page', async ({ page }) => {
  await page.goto('/demo')
  await expect(page.getByRole('heading', { name: 'Guided tour' })).toBeVisible()

  await page.getByRole('button', { name: 'Open as Asha' }).click()
  await expect(page).toHaveURL(/\/items\/\d+\/matches$/)
  await expect(page.getByText('Black leather wallet').first()).toBeVisible()
  await expect(page.getByText(/not the probability/)).toBeVisible()

  await page.goto('/demo')
  await page.getByRole('button', { name: 'Open as Ravi' }).click()
  await expect(page).toHaveURL(/\/claims\/\d+$/)
  await expect(page.getByText('Finder confirmed · owner pending')).toBeVisible()

  await page.goto('/demo')
  await page.getByRole('button', { name: 'Open as Admin' }).click()
  await expect(page).toHaveURL(/\/admin$/)
})

test('the demo states its mode, and a read-only demo refuses every change', async ({ page }) => {
  const config = await (await page.request.get('/api/meta/config')).json()
  await page.goto('/browse')
  const banner = page.getByText(config.demoReadOnly ? /Public demo: browsing and sign-in work/ : /Demo data loaded/)
  await expect(banner).toBeVisible()
  if (!config.demoReadOnly) return

  await page.goto('/demo')
  await page.getByRole('button', { name: 'Open as Asha' }).click()
  await expect(page).toHaveURL(/\/matches$/)
  const status = await page.evaluate(async () => {
    const token = document.cookie.split('; ').find((c) => c.startsWith('XSRF-TOKEN='))?.split('=')[1] ?? ''
    const response = await fetch('/api/notifications/read-all', { method: 'POST', headers: { 'X-XSRF-TOKEN': token } })
    return { status: response.status, code: (await response.json()).code }
  })
  expect(status).toEqual({ status: 403, code: 'DEMO_READ_ONLY' })
})
