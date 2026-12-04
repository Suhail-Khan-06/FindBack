import { expect, type Browser, type Page } from '@playwright/test'

export const DEMO_PASSWORD = 'findback-demo'

let counter = 0
export function uniqueEmail(prefix: string): string {
  counter += 1
  return `${prefix}.${Date.now().toString(36)}${counter}@e2e.test`
}

export async function register(browser: Browser, name: string): Promise<Page> {
  const context = await browser.newContext()
  const page = await context.newPage()
  await page.goto('/register')
  await page.getByLabel('Full name').fill(name)
  await page.getByLabel('Email').fill(uniqueEmail(name.split(' ')[0]!.toLowerCase()))
  await page.getByLabel('Password', { exact: true }).fill('e2e-password-123')
  await page.getByRole('button', { name: 'Create account' }).click()
  await expect(page).toHaveURL(/\/dashboard$/)
  return page
}

export async function login(browser: Browser, email: string, password = DEMO_PASSWORD): Promise<Page> {
  const context = await browser.newContext()
  const page = await context.newPage()
  await page.goto('/login')
  await page.getByLabel('Email').fill(email)
  await page.getByLabel('Password', { exact: true }).fill(password)
  await page.getByRole('button', { name: 'Sign in' }).click()
  await expect(page).toHaveURL(/\/dashboard$/)
  return page
}

export interface ItemInput {
  type: 'lost' | 'found'
  category: RegExp
  title: string
  description: string
  location: string
  color?: string
  brand?: string
  question?: string
  answer?: string
}

/** Fills and submits the report form; returns the new report id (from the matches URL). */
export async function report(page: Page, item: ItemInput): Promise<number> {
  await page.goto(`/report/${item.type}`)
  await page.getByRole('radio', { name: item.category }).click()
  await page.getByLabel('Title').fill(item.title)
  if (item.brand) await page.getByLabel('Brand').fill(item.brand)
  if (item.color) await page.getByRole('radio', { name: item.color, exact: true }).click()
  await page.getByLabel('Description').fill(item.description)
  await page.getByLabel(item.type === 'lost' ? 'Where did you last have it?' : 'Where did you find it?').selectOption({ label: item.location })
  if (item.question) await page.getByLabel('Verification question').fill(item.question)
  if (item.answer) await page.getByLabel(/Expected answer/).fill(item.answer)
  await page.getByRole('button', { name: /^Publish/ }).click()
  await expect(page).toHaveURL(/\/items\/\d+\/matches\?new=1$/)
  return Number(page.url().match(/items\/(\d+)/)![1])
}
