import { afterEach, describe, expect, it, vi } from 'vitest'
import { screen } from '@testing-library/react'
import { RequireAuth } from './RequireAuth'
import { admin, alice, mockApi, renderAt } from '@/test/utils'

afterEach(() => vi.unstubAllGlobals())

describe('RequireAuth', () => {
  it('sends anonymous visitors to sign in and remembers where they were going', async () => {
    mockApi({}, null)
    renderAt(<RequireAuth><p>secret</p></RequireAuth>, { route: '/claims/5?tab=x', path: '/claims/:id' })
    expect(await screen.findByTestId('location')).toHaveTextContent('/login?next=%2Fclaims%2F5%3Ftab%3Dx')
  })

  it('keeps regular users out of moderation pages', async () => {
    mockApi({}, alice)
    renderAt(<RequireAuth admin><p>moderation</p></RequireAuth>, { route: '/admin', path: '/admin' })
    expect(await screen.findByTestId('location')).toHaveTextContent('/dashboard')
  })

  it('renders protected content for the right role', async () => {
    mockApi({}, admin)
    renderAt(<RequireAuth admin><p>moderation</p></RequireAuth>, { route: '/admin', path: '/admin' })
    expect(await screen.findByText('moderation')).toBeInTheDocument()
  })
})
