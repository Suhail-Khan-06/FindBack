import { expect, test } from '@playwright/test'
import { register } from './helpers'

test('mobile navigation and report flow fit a phone screen', async ({ browser }) => {
  const page = await register(browser, 'Mo Bile')
  const nav = page.getByRole('navigation', { name: 'Mobile' })
  await expect(nav).toBeVisible()
  await nav.getByRole('link', { name: 'Report' }).click()
  await page.getByRole('link', { name: /I lost something/ }).click()
  await expect(page.getByRole('heading', { name: 'What did you lose?' })).toBeVisible()
  const overflow = await page.evaluate(() => document.documentElement.scrollWidth - window.innerWidth)
  expect(overflow).toBeLessThanOrEqual(0)
})
