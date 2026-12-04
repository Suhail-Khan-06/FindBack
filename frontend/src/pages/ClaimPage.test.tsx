import { afterEach, describe, expect, it, vi } from 'vitest'
import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import ClaimPage from './ClaimPage'
import { mockApi, renderAt } from '@/test/utils'
import { claim } from '@/test/fixtures'

afterEach(() => vi.unstubAllGlobals())

const routes = (c: ReturnType<typeof claim>, extra = {}) => ({
  'GET /api/claims/5': c,
  'GET /api/claims/5/messages': [],
  ...extra,
})

describe('ClaimPage', () => {
  it('lets the finder approve after confirming, and never auto-approves', async () => {
    document.cookie = 'XSRF-TOKEN=t; path=/'
    const approved = claim({
      status: 'APPROVED', decidedAt: '2026-03-12T11:00:00Z',
      actions: { canApprove: false, canReject: false, canWithdraw: false, canConfirmHandover: true, canMessage: true },
    })
    const { calls } = mockApi(routes(claim(), { 'POST /api/claims/5/approve': approved }))
    renderAt(<ClaimPage />, { route: '/claims/5', path: '/claims/:id' })

    expect(await screen.findByText('A physics record and a red keychain')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: /approve claim/i }))
    expect(calls.some((c) => c.url.endsWith('/approve'))).toBe(false)
    await userEvent.click(await screen.findByRole('button', { name: 'Approve' }))
    await waitFor(() => expect(screen.getByRole('button', { name: /confirm handover/i })).toBeInTheDocument())
    expect(calls.filter((c) => c.url.endsWith('/approve'))).toHaveLength(1)
  })

  it('shows the claimant only the actions the server allows', async () => {
    mockApi(routes(claim({
      viewerRole: 'CLAIMANT',
      actions: { canApprove: false, canReject: false, canWithdraw: true, canConfirmHandover: false, canMessage: true },
    })))
    renderAt(<ClaimPage />, { route: '/claims/5', path: '/claims/:id' })
    expect(await screen.findByRole('button', { name: /withdraw claim/i })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /approve/i })).not.toBeInTheDocument()
    expect(screen.getByText('Your answer')).toBeInTheDocument()
  })

  it('tells a party who already confirmed that the other side still has to', async () => {
    mockApi(routes(claim({
      status: 'APPROVED', viewerRole: 'FINDER',
      handover: { finderConfirmed: true, claimantConfirmed: false, completedAt: null },
      actions: { canApprove: false, canReject: false, canWithdraw: false, canConfirmHandover: false, canMessage: true },
    })))
    renderAt(<ClaimPage />, { route: '/claims/5', path: '/claims/:id' })
    expect(await screen.findByText(/Waiting for the other person to confirm/)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Confirm handover/ })).not.toBeInTheDocument()
    expect(screen.queryByText(/Both sides confirmed the handover/)).not.toBeInTheDocument()
  })

  it('marks the item returned only once both sides confirmed', async () => {
    mockApi(routes(claim({
      status: 'APPROVED', viewerRole: 'CLAIMANT',
      handover: { finderConfirmed: true, claimantConfirmed: true, completedAt: '2026-03-13T09:00:00Z' },
      actions: { canApprove: false, canReject: false, canWithdraw: false, canConfirmHandover: false, canMessage: false },
    })))
    renderAt(<ClaimPage />, { route: '/claims/5', path: '/claims/:id' })
    expect(await screen.findByText(/Both sides confirmed the handover/)).toBeInTheDocument()
    expect(screen.getByText('This conversation is closed.')).toBeInTheDocument()
  })
})
