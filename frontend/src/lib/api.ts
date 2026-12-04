import type {
  AdminReport, AdminStats, AdminUser, AppNotification, AuditEntry, CampusLocation, ClaimDetail, ClaimStatus,
  ClaimSummary, Conversation, Dashboard, Flag, FlagReason, FlagStatus, Match, Message, Page, PublicStats, SearchPage, Recovery,
  ReportDetail, ReportFormPayload, ReportStatus, ReportSummary, ReportType, SearchSort, Category, User,
} from './types'

export interface FieldError {
  field: string
  message: string
}

/** An RFC 9457 problem returned by the API, with FindBack's machine-readable `code`. */
export class ApiError extends Error {
  readonly status: number
  readonly code: string
  readonly fieldErrors: FieldError[]

  constructor(status: number, code: string, message: string, fieldErrors: FieldError[] = []) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.code = code
    this.fieldErrors = fieldErrors
  }
}

const SAFE_METHODS = new Set(['GET', 'HEAD', 'OPTIONS'])

function readCookie(name: string): string | null {
  const match = document.cookie.split('; ').find((c) => c.startsWith(`${name}=`))
  return match ? decodeURIComponent(match.slice(name.length + 1)) : null
}

/**
 * Spring Security sets XSRF-TOKEN as a readable cookie; it must be echoed in X-XSRF-TOKEN on every
 * state-changing request. If the cookie is missing (first visit), fetch it once.
 */
let csrfPromise: Promise<void> | null = null
async function ensureCsrf(): Promise<string | null> {
  let token = readCookie('XSRF-TOKEN')
  if (!token) {
    csrfPromise ??= fetch('/api/auth/csrf', { credentials: 'same-origin' }).then(() => undefined)
    await csrfPromise
    csrfPromise = null
    token = readCookie('XSRF-TOKEN')
  }
  return token
}

type Query = Record<string, string | number | boolean | null | undefined | (string | number)[]>

function withQuery(path: string, query?: Query): string {
  if (!query) return path
  const params = new URLSearchParams()
  for (const [key, value] of Object.entries(query)) {
    if (value === undefined || value === null || value === '') continue
    if (Array.isArray(value)) value.forEach((v) => params.append(key, String(v)))
    else params.append(key, String(value))
  }
  const qs = params.toString()
  return qs ? `${path}?${qs}` : path
}

async function request<T>(method: string, path: string, body?: unknown, retried = false): Promise<T> {
  const headers: Record<string, string> = { Accept: 'application/json' }
  let payload: BodyInit | undefined
  if (body instanceof FormData) {
    payload = body
  } else if (body !== undefined) {
    headers['Content-Type'] = 'application/json'
    payload = JSON.stringify(body)
  }
  if (!SAFE_METHODS.has(method)) {
    const token = await ensureCsrf()
    if (token) headers['X-XSRF-TOKEN'] = token
  }
  let response: Response
  try {
    response = await fetch(path, { method, headers, body: payload, credentials: 'same-origin' })
  } catch {
    throw new ApiError(0, 'NETWORK_ERROR', 'Could not reach FindBack. Check your connection and try again.')
  }
  if (response.status === 204) return undefined as T
  const text = await response.text()
  const data: unknown = text ? safeJson(text) : undefined
  if (response.ok) return data as T

  const problem = (data ?? {}) as { code?: string; detail?: string; errors?: FieldError[] }
  // A rotated CSRF token (e.g. after login in another tab) is retried once with the fresh cookie.
  if (response.status === 403 && problem.code === 'CSRF_INVALID' && !retried) {
    return request<T>(method, path, body, true)
  }
  throw new ApiError(
    response.status,
    problem.code ?? `HTTP_${response.status}`,
    problem.detail ?? defaultMessage(response.status),
    problem.errors ?? [],
  )
}

function safeJson(text: string): unknown {
  try {
    return JSON.parse(text)
  } catch {
    return undefined
  }
}

function defaultMessage(status: number): string {
  if (status === 401) return 'Please sign in to continue.'
  if (status === 403) return 'You do not have permission to do that.'
  if (status === 404) return 'We could not find that.'
  if (status === 429) return 'Too many attempts. Please wait a moment and try again.'
  if (status >= 500) return 'Something went wrong on our side. Please try again.'
  return 'The request could not be completed.'
}

const get = <T>(path: string, query?: Query) => request<T>('GET', withQuery(path, query))
const post = <T>(path: string, body?: unknown) => request<T>('POST', path, body)
const put = <T>(path: string, body?: unknown) => request<T>('PUT', path, body)
const del = <T>(path: string) => request<T>('DELETE', path)

export interface SearchParams {
  type?: ReportType
  q?: string
  category?: Category[]
  location?: string
  from?: string
  to?: string
  sort?: SearchSort
  page?: number
  size?: number
}

export const api = {
  auth: {
    me: () => get<User>('/api/auth/me'),
    session: () => get<{ authenticated: boolean; user: User | null }>('/api/auth/session'),
    login: (email: string, password: string) => post<User>('/api/auth/login', { email, password }),
    register: (displayName: string, email: string, password: string) =>
      post<User>('/api/auth/register', { displayName, email, password }),
    logout: () => post<void>('/api/auth/logout'),
  },
  meta: {
    locations: () => get<CampusLocation[]>('/api/locations'),
    stats: () => get<PublicStats>('/api/meta/stats'),
    config: () => get<{ demoReadOnly: boolean; demoAccounts: boolean }>('/api/meta/config'),
  },
  reports: {
    search: (params: SearchParams) => get<SearchPage<ReportSummary>>('/api/reports', { ...params }),
    get: (id: number) => get<ReportDetail>(`/api/reports/${id}`),
    create: (type: ReportType, form: ReportFormPayload) =>
      post<ReportDetail>(`/api/reports/${type === 'LOST' ? 'lost' : 'found'}`, form),
    update: (id: number, form: ReportFormPayload) => put<ReportDetail>(`/api/reports/${id}`, form),
    close: (id: number, note?: string) => post<ReportDetail>(`/api/reports/${id}/close`, { note: note ?? null }),
    reopen: (id: number) => post<ReportDetail>(`/api/reports/${id}/reopen`),
    archive: (id: number) => post<ReportDetail>(`/api/reports/${id}/archive`),
    uploadPhoto: (id: number, file: Blob) => {
      const data = new FormData()
      data.append('file', file, 'photo.jpg')
      return post<ReportDetail>(`/api/reports/${id}/photo`, data)
    },
    deletePhoto: (id: number) => del<void>(`/api/reports/${id}/photo`),
    mine: (group: 'active' | 'resolved' | 'archived' | 'all', page = 0) =>
      get<Page<ReportSummary>>('/api/me/reports', { group, page, size: 50 }),
    matches: (id: number) => get<Match[]>(`/api/reports/${id}/matches`),
    flag: (id: number, reason: FlagReason, details?: string) =>
      post<void>(`/api/reports/${id}/flags`, { reason, details: details ?? null }),
  },
  claims: {
    submit: (reportId: number, verificationAnswer: string, supportingDetails: string | null, lostReportId: number | null) =>
      post<ClaimDetail>(`/api/reports/${reportId}/claims`, { verificationAnswer, supportingDetails, lostReportId }),
    forReport: (reportId: number) => get<ClaimSummary[]>(`/api/reports/${reportId}/claims`),
    mine: () => get<Page<ClaimSummary>>('/api/me/claims', { size: 50 }),
    get: (id: number) => get<ClaimDetail>(`/api/claims/${id}`),
    approve: (id: number, note?: string) => post<ClaimDetail>(`/api/claims/${id}/approve`, { note: note ?? null }),
    reject: (id: number, note?: string) => post<ClaimDetail>(`/api/claims/${id}/reject`, { note: note ?? null }),
    withdraw: (id: number) => post<ClaimDetail>(`/api/claims/${id}/withdraw`),
    confirmHandover: (id: number) => post<ClaimDetail>(`/api/claims/${id}/confirm-handover`),
    messages: (id: number) => get<Message[]>(`/api/claims/${id}/messages`),
    send: (id: number, body: string) => post<Message>(`/api/claims/${id}/messages`, { body }),
    conversations: () => get<Page<Conversation>>('/api/conversations', { size: 50 }),
  },
  notifications: {
    list: (unreadOnly = false, page = 0) =>
      get<Page<AppNotification>>('/api/notifications', { unreadOnly, page, size: 30 }),
    unreadCount: () => get<{ count: number }>('/api/notifications/unread-count'),
    markRead: (id: number) => post<void>(`/api/notifications/${id}/read`),
    markAllRead: () => post<{ updated: number }>('/api/notifications/read-all'),
  },
  me: {
    dashboard: () => get<Dashboard>('/api/me/dashboard'),
    history: () => get<Recovery[]>('/api/me/history'),
  },
  admin: {
    stats: () => get<AdminStats>('/api/admin/stats'),
    flags: (status: FlagStatus = 'OPEN', page = 0) => get<Page<Flag>>('/api/admin/flags', { status, page }),
    dismissFlag: (id: number, note?: string) => post<void>(`/api/admin/flags/${id}/dismiss`, { note: note ?? null }),
    reports: (status?: ReportStatus, page = 0) => get<Page<AdminReport>>('/api/admin/reports', { status, page }),
    removeReport: (id: number, reason: string) => post<void>(`/api/admin/reports/${id}/remove`, { reason }),
    restoreReport: (id: number) => post<void>(`/api/admin/reports/${id}/restore`),
    users: (q?: string, page = 0) => get<Page<AdminUser>>('/api/admin/users', { q, page }),
    suspend: (id: number, reason: string) => post<void>(`/api/admin/users/${id}/suspend`, { reason }),
    reinstate: (id: number) => post<void>(`/api/admin/users/${id}/reinstate`),
    claims: (status: ClaimStatus = 'APPROVED', page = 0) =>
      get<Page<ClaimSummary>>('/api/admin/claims', { status, page }),
    revokeClaim: (id: number, reason: string) => post<ClaimDetail>(`/api/admin/claims/${id}/revoke`, { reason }),
    audit: (page = 0) => get<Page<AuditEntry>>('/api/admin/audit', { page }),
  },
}

export function errorMessage(error: unknown): string {
  if (error instanceof ApiError) return error.message
  if (error instanceof Error) return error.message
  return 'Something went wrong.'
}
