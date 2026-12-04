// Captures every main page at desktop and mobile sizes against a running FindBack (default http://localhost:8088).
// Usage: node scripts/screenshots.mjs [outDir] [baseUrl]
// Uses the locally installed Google Chrome (channel "chrome"), so no browser download is needed.
import { chromium } from '@playwright/test'
import fs from 'node:fs'
import path from 'node:path'

const outDir = process.argv[2] ?? '../docs/screenshots'
const base = process.argv[3] ?? 'http://localhost:8088'
fs.mkdirSync(outDir, { recursive: true })

const viewports = { desktop: { width: 1440, height: 900 }, mobile: { width: 390, height: 844 } }
const errors = []

async function login(page, email) {
  await page.goto(`${base}/login`)
  await page.getByLabel('Email').fill(email)
  await page.getByLabel('Password', { exact: true }).fill('findback-demo')
  await page.getByRole('button', { name: 'Sign in' }).click()
  await page.waitForURL('**/dashboard')
}

async function shoot(page, name, kind) {
  await page.waitForLoadState('networkidle')
  await page.waitForTimeout(300)
  await page.screenshot({ path: path.join(outDir, `${name}-${kind}.png`), fullPage: kind === 'desktop' })
  console.log('saved', `${name}-${kind}.png`)
}

const browser = await chromium.launch({ channel: 'chrome' })
for (const [kind, viewport] of Object.entries(viewports)) {
  const anon = await browser.newContext({ viewport, deviceScaleFactor: kind === 'mobile' ? 2 : 1 })
  let page = await anon.newPage()
  page.on('console', (m) => m.type() === 'error' && errors.push(`${kind} ${page.url()}: ${m.text()}`))
  page.on('pageerror', (e) => errors.push(`${kind} ${page.url()}: ${e.message}`))
  await page.goto(base)
  await shoot(page, '01-landing', kind)
  await page.goto(`${base}/browse`)
  await shoot(page, '02-browse', kind)
  await page.goto(`${base}/login`)
  await shoot(page, '03-login', kind)
  await anon.close()

  const ctx = await browser.newContext({ viewport, deviceScaleFactor: kind === 'mobile' ? 2 : 1 })
  page = await ctx.newPage()
  page.on('console', (m) => m.type() === 'error' && errors.push(`${kind} ${page.url()}: ${m.text()}`))
  page.on('pageerror', (e) => errors.push(`${kind} ${page.url()}: ${e.message}`))
  await login(page, 'meera@findback.demo')
  await shoot(page, '04-dashboard', kind)
  const lostId = await page.evaluate(async () => {
    const r = await fetch('/api/me/reports?group=active').then((x) => x.json())
    return r.content.find((x) => x.type === 'LOST').id
  })
  await page.goto(`${base}/items/${lostId}`)
  await shoot(page, '05-item-detail-owner', kind)
  await page.goto(`${base}/items/${lostId}/matches`)
  await shoot(page, '06-matches', kind)
  await page.goto(`${base}/report/lost`)
  await shoot(page, '07-report-lost', kind)
  await page.goto(`${base}/report/found`)
  await shoot(page, '08-report-found', kind)
  await page.goto(`${base}/history`)
  await shoot(page, '09-history', kind)
  await ctx.close()

  const ravi = await browser.newContext({ viewport, deviceScaleFactor: kind === 'mobile' ? 2 : 1 })
  page = await ravi.newPage()
  page.on('pageerror', (e) => errors.push(`${kind} ${page.url()}: ${e.message}`))
  await login(page, 'ravi@findback.demo')
  const claimId = await page.evaluate(async () => {
    const r = await fetch('/api/me/claims').then((x) => x.json())
    return r.content[0].id
  })
  await page.goto(`${base}/claims/${claimId}`)
  await shoot(page, '10-claim', kind)
  await page.goto(`${base}/inbox`)
  await shoot(page, '11-notifications', kind)
  await page.goto(`${base}/inbox?tab=messages&claim=${claimId}`)
  await shoot(page, '12-conversations', kind)
  await ravi.close()

  const admin = await browser.newContext({ viewport, deviceScaleFactor: kind === 'mobile' ? 2 : 1 })
  page = await admin.newPage()
  page.on('pageerror', (e) => errors.push(`${kind} ${page.url()}: ${e.message}`))
  await login(page, 'admin@findback.demo')
  await page.goto(`${base}/admin`)
  await shoot(page, '13-admin-overview', kind)
  await page.goto(`${base}/admin?tab=flags`)
  await shoot(page, '14-admin-flags', kind)
  await admin.close()
}
await browser.close()
if (errors.length) {
  console.log('\nBrowser errors:\n' + errors.join('\n'))
  process.exitCode = 1
} else {
  console.log('\nNo console errors.')
}
