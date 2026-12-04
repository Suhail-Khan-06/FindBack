import { afterEach, describe, expect, it, vi } from 'vitest'
import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import MatchesPage from './MatchesPage'
import { mockApi, renderAt } from '@/test/utils'
import { detail, match, summary } from '@/test/fixtures'

afterEach(() => vi.unstubAllGlobals())

const lost = detail({ id: 3, type: 'LOST', viewerIsOwner: true, verificationQuestion: null })

describe('MatchesPage', () => {
  it('ranks candidates with their score, tier and an honest explanation', async () => {
    mockApi({
      'GET /api/reports/3': lost,
      'GET /api/reports/3/matches': [
        match(),
        match({
          report: summary({ id: 11, title: 'Navy blue backpack', brand: 'Skybags' }), score: 0.6185, tier: 'POSSIBLE',
          tierLabel: 'Possible match', conflicting: ['Different brand (Wildcraft vs Skybags)'],
        }),
      ],
    })
    renderAt(<MatchesPage />, { route: '/items/3/matches', path: '/items/:id/matches' })
    await screen.findByText('Navy blue backpack')
    const cards = screen.getAllByRole('listitem').filter((li) => li.parentElement?.tagName === 'OL')
    expect(cards).toHaveLength(2)
    expect(within(cards[0]!).getByText('91')).toBeInTheDocument()
    expect(within(cards[0]!).getByText('Strong potential match')).toBeInTheDocument()
    expect(screen.getByText(/not the probability/i)).toBeInTheDocument()

    // The top match is expanded by default; the second reveals its conflicts on demand.
    expect(within(cards[0]!).getByText('Same brand (Wildcraft)')).toBeInTheDocument()
    expect(within(cards[1]!).queryByText(/Different brand/)).not.toBeInTheDocument()
    await userEvent.click(within(cards[1]!).getByRole('button', { name: /why this was suggested/i }))
    expect(within(cards[1]!).getByText('Different brand (Wildcraft vs Skybags)')).toBeInTheDocument()
  })

  it('offers "This is mine" with the lost report linked', async () => {
    mockApi({ 'GET /api/reports/3': lost, 'GET /api/reports/3/matches': [match()] })
    renderAt(<MatchesPage />, { route: '/items/3/matches', path: '/items/:id/matches' })
    const link = await screen.findByRole('link', { name: 'This is mine' })
    expect(link).toHaveAttribute('href', '/items/10/claim?lost=3')
  })

  it('explains the empty state instead of showing a blank page', async () => {
    mockApi({ 'GET /api/reports/3': lost, 'GET /api/reports/3/matches': [] })
    renderAt(<MatchesPage />, { route: '/items/3/matches', path: '/items/:id/matches' })
    expect(await screen.findByText('No likely matches yet')).toBeInTheDocument()
  })
})
