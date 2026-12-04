import { expect, test } from '@playwright/test'
import { login, register, report } from './helpers'

test('a flagged listing is removed by a moderator and disappears from browse', async ({ browser }) => {
  const tag = Date.now().toString(36).slice(-5)
  const spammer = await register(browser, 'Sam Spammer')
  const id = await report(spammer, {
    type: 'found', category: /Electronics/, title: `Cheap laptops ${tag}`, location: 'Central Canteen',
    description: `Selling laptops at great prices, ask me ${tag}.`, question: 'Which laptop do you want to buy?',
  })

  const reporter = await register(browser, 'Rita Reporter')
  await reporter.goto(`/items/${id}`)
  await reporter.getByRole('button', { name: 'Report a problem' }).click()
  await reporter.getByLabel('Reason').selectOption('SPAM')
  await reporter.getByRole('button', { name: 'Send to moderators' }).click()
  await expect(reporter.getByText(/a moderator will take a look/)).toBeVisible()

  const admin = await login(browser, 'admin@findback.demo')
  await admin.goto('/admin?tab=flags')
  const flag = admin.locator('div.rounded-xl', { hasText: `Cheap laptops ${tag}` }).first()
  await flag.getByRole('button', { name: 'Remove listing' }).click()
  await admin.getByLabel(/Reason/).fill('Advertising is not allowed.')
  await admin.getByRole('button', { name: 'Remove listing' }).last().click()
  await expect(admin.getByText('Listing removed')).toBeVisible()

  await admin.goto('/admin?tab=audit')
  await expect(admin.getByText('REPORT_REMOVED').first()).toBeVisible()

  const visitor = await browser.newPage()
  await visitor.goto(`/browse?q=${tag}`)
  await expect(visitor.getByText('No items match')).toBeVisible()
  await spammer.goto('/inbox')
  await expect(spammer.getByText(/was removed/).first()).toBeVisible()
})
