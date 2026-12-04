import { afterEach, describe, expect, it, vi } from 'vitest'
import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import ReportFormPage from './ReportFormPage'
import { mockApi, renderAt } from '@/test/utils'
import { detail } from '@/test/fixtures'

afterEach(() => vi.unstubAllGlobals())

const locations = [{ code: 'LIBRARY', name: 'Central Library', zone: 'Central', collectionPoint: true }]

async function fillBasics() {
  await userEvent.click(await screen.findByRole('radio', { name: /wallets/i }))
  await userEvent.type(screen.getByLabelText('Title'), 'Black leather wallet')
  await userEvent.type(screen.getByLabelText('Description'), 'Bi-fold wallet with a torn corner.')
  await userEvent.selectOptions(screen.getByLabelText('Where did you find it?'), 'LIBRARY')
}

describe('ReportFormPage', () => {
  it('requires a verification question for found items', async () => {
    const { calls } = mockApi({ 'GET /api/locations': locations })
    renderAt(<ReportFormPage type="FOUND" />, { route: '/report/found', path: '/report/found' })
    await screen.findByRole('option', { name: 'Central Library' })
    await fillBasics()
    await userEvent.click(screen.getByRole('button', { name: 'Publish found report' }))
    expect(await screen.findByText(/only the real owner can answer/)).toBeInTheDocument()
    expect(calls.some((c) => c.method === 'POST')).toBe(false)
  })

  it('warns about phone numbers in public fields before submitting', async () => {
    mockApi({ 'GET /api/locations': locations })
    renderAt(<ReportFormPage type="FOUND" />, { route: '/report/found', path: '/report/found' })
    await screen.findByRole('option', { name: 'Central Library' })
    await fillBasics()
    await userEvent.type(screen.getByLabelText('Description'), ' Call 98765 43210')
    await userEvent.click(screen.getByRole('button', { name: 'Publish found report' }))
    expect(await screen.findByText(/Looks like a phone number/)).toBeInTheDocument()
  })

  it('creates the report with a normalised payload and opens its matches', async () => {
    document.cookie = 'XSRF-TOKEN=t; path=/'
    const { calls } = mockApi({
      'GET /api/locations': locations,
      'POST /api/reports/found': detail({ id: 42 }),
    })
    renderAt(<ReportFormPage type="FOUND" />, { route: '/report/found', path: '/report/found' })
    await screen.findByRole('option', { name: 'Central Library' })
    await fillBasics()
    await userEvent.click(screen.getByRole('radio', { name: 'Black' }))
    await userEvent.type(screen.getByLabelText('Verification question'), 'What is printed on the front card?')
    await userEvent.click(screen.getByRole('button', { name: 'Publish found report' }))
    expect(await screen.findByTestId('location')).toHaveTextContent('/items/42/matches?new=1')
    expect(calls.find((c) => c.method === 'POST')!.body).toMatchObject({
      title: 'Black leather wallet', category: 'WALLETS', color: 'BLACK', brand: null, locationCode: 'LIBRARY',
      occurredTime: null, verificationQuestion: 'What is printed on the front card?', privateNotes: null,
    })
  })
})
