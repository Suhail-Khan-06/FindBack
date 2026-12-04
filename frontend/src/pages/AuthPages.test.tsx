import { afterEach, describe, expect, it, vi } from 'vitest'
import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { LoginPage, RegisterPage } from './AuthPages'
import { alice, mockApi, problem, renderAt } from '@/test/utils'

afterEach(() => vi.unstubAllGlobals())

describe('LoginPage', () => {
  it('validates fields on the client before calling the API', async () => {
    const { calls } = mockApi({}, null)
    renderAt(<LoginPage />, { route: '/login', path: '/login' })
    await userEvent.click(await screen.findByRole('button', { name: 'Sign in' }))
    expect(await screen.findByText('Enter your email')).toBeInTheDocument()
    expect(screen.getByText('Enter your password')).toBeInTheDocument()
    expect(screen.getByLabelText('Email')).toHaveAttribute('aria-invalid', 'true')
    expect(calls.some((c) => c.url.includes('/login'))).toBe(false)
  })

  it('shows the server message for bad credentials', async () => {
    document.cookie = 'XSRF-TOKEN=t; path=/'
    mockApi({ 'POST /api/auth/login': problem(401, 'BAD_CREDENTIALS', 'Email or password is incorrect') }, null)
    renderAt(<LoginPage />, { route: '/login', path: '/login' })
    await userEvent.type(await screen.findByLabelText('Email'), 'alice@example.test')
    await userEvent.type(screen.getByLabelText('Password'), 'wrong-password')
    await userEvent.click(screen.getByRole('button', { name: 'Sign in' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Email or password is incorrect')
  })

  it('signs in and returns to a safe "next" destination only', async () => {
    document.cookie = 'XSRF-TOKEN=t; path=/'
    const { calls } = mockApi({ 'POST /api/auth/login': alice }, null)
    renderAt(<LoginPage />, { route: '/login?next=%2F%2Fevil.example', path: '/login' })
    await userEvent.type(await screen.findByLabelText('Email'), 'alice@example.test')
    await userEvent.type(screen.getByLabelText('Password'), 'correct-horse')
    await userEvent.click(screen.getByRole('button', { name: 'Sign in' }))
    expect(await screen.findByTestId('location')).toHaveTextContent('/dashboard')
    expect(calls.find((c) => c.url === '/api/auth/login')!.body).toEqual({ email: 'alice@example.test', password: 'correct-horse' })
  })
})

describe('RegisterPage', () => {
  it('maps server field errors onto the matching inputs', async () => {
    document.cookie = 'XSRF-TOKEN=t; path=/'
    mockApi({
      'POST /api/auth/register': problem(409, 'EMAIL_TAKEN', 'Exists', [{ field: 'email', message: 'An account with this email already exists' }]),
    }, null)
    renderAt(<RegisterPage />, { route: '/register', path: '/register' })
    await userEvent.type(await screen.findByLabelText('Full name'), 'Alice Thomas')
    await userEvent.type(screen.getByLabelText('Email'), 'alice@example.test')
    await userEvent.type(screen.getByLabelText('Password'), 'long-enough-pw')
    await userEvent.click(screen.getByRole('button', { name: 'Create account' }))
    await waitFor(() => expect(screen.getByText('An account with this email already exists')).toBeInTheDocument())
  })

  it('rejects short passwords client-side', async () => {
    mockApi({}, null)
    renderAt(<RegisterPage />, { route: '/register', path: '/register' })
    await userEvent.type(await screen.findByLabelText('Password'), 'short')
    await userEvent.click(screen.getByRole('button', { name: 'Create account' }))
    expect(await screen.findByText('Use at least 8 characters')).toBeInTheDocument()
  })
})
