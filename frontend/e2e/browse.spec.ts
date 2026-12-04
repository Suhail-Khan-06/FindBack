import { expect, test } from '@playwright/test'

test('visitors can search and filter without signing in', async ({ page }) => {
  await page.goto('/browse')
  await expect(page.getByRole('heading', { name: 'Browse lost & found' })).toBeVisible()
  await page.getByLabel('Search by keyword').fill('wildcraft')
  await expect(page).toHaveURL(/q=wildcraft/)
  await expect(page.getByRole('link', { name: /Blue Wildcraft backpack/ }).first()).toBeVisible()

  await page.getByRole('tab', { name: 'Found' }).click()
  await expect(page).toHaveURL(/type=FOUND/)
  await expect(page.getByText(/^\d+ items? for “wildcraft”$/)).toBeVisible()
})

test('an impossible search shows a helpful empty state', async ({ page }) => {
  await page.goto('/browse?q=zzzyyyxxx-not-a-thing')
  await expect(page.getByText('No items match')).toBeVisible()
  await page.getByRole('button', { name: 'Clear filters' }).click()
  await expect(page).toHaveURL(/\/browse$/)
})

test('public item pages never expose private fields', async ({ page }) => {
  await page.goto('/browse?type=FOUND&q=wallet')
  await page.getByRole('link', { name: /Black leather wallet/ }).first().click()
  await expect(page.getByText(/Sign in to answer the finder/)).toBeVisible()
  await expect(page.getByText(/metro card with a cat sticker/i)).toHaveCount(0) // the finder's expected answer
  await expect(page.getByText('Verification question')).toHaveCount(0)
})
