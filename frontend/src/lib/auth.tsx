import type { ReactNode } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api, ApiError } from './api'
import { AuthContext, meQueryKey, type AuthState } from './auth-context'
import type { User } from './types'

async function fetchMe(): Promise<User | null> {
  try {
    return (await api.auth.session()).user
  } catch (e) {
    // A suspended account's session is ended by the server with 403; treat it as signed out.
    if (e instanceof ApiError && (e.status === 401 || e.status === 403)) return null
    throw e
  }
}

export function AuthProvider({ children }: { children: ReactNode }) {
  const queryClient = useQueryClient()
  const me = useQuery({ queryKey: meQueryKey, queryFn: fetchMe, staleTime: 5 * 60_000, retry: 1 })

  const onSignedIn = (user: User) => {
    // A new session means every cached, user-specific query is stale.
    queryClient.removeQueries({ predicate: (q) => q.queryKey[0] !== 'auth' })
    queryClient.setQueryData(meQueryKey, user)
  }

  const loginMutation = useMutation({
    mutationFn: ({ email, password }: { email: string; password: string }) => api.auth.login(email, password),
    onSuccess: onSignedIn,
  })
  const registerMutation = useMutation({
    mutationFn: (v: { displayName: string; email: string; password: string }) =>
      api.auth.register(v.displayName, v.email, v.password),
    onSuccess: onSignedIn,
  })

  const value: AuthState = {
    user: me.data ?? null,
    loading: me.isPending,
    login: (email, password) => loginMutation.mutateAsync({ email, password }),
    register: (displayName, email, password) => registerMutation.mutateAsync({ displayName, email, password }),
    logout: async () => {
      try {
        await api.auth.logout()
      } finally {
        queryClient.clear()
        queryClient.setQueryData(meQueryKey, null)
      }
    },
  }
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}
