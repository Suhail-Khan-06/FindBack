import { useState } from 'react'
import { Link, useSearchParams } from 'react-router'
import { keepPreviousData, useQuery, useQueryClient } from '@tanstack/react-query'
import { toast } from 'sonner'
import { Ban, CheckCircle2, Eye, Flag, RotateCcw, Search, ShieldOff, Trash2, Undo2, UserCheck } from 'lucide-react'
import { ActionDialog } from '@/components/ActionDialog'
import { ItemRow } from '@/components/ItemCard'
import { Pagination } from '@/components/Pagination'
import { ClaimStatusBadge, StatusBadge, TypeBadge } from '@/components/StatusBadge'
import { EmptyState, ErrorState, PageHeader } from '@/components/States'
import { WeeklyChart } from '@/components/WeeklyChart'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card'
import { Input, NativeSelect } from '@/components/ui/input'
import { Skeleton } from '@/components/ui/skeleton'
import { Tabs, TabsList, TabsTrigger } from '@/components/ui/tabs'
import { api } from '@/lib/api'
import { useAuth } from '@/lib/auth-context'
import { CATEGORY_LABELS, FLAG_REASON_LABELS, STATUS_LABELS, formatDateTime, timeAgo } from '@/lib/format'
import type { ClaimStatus, FlagStatus, ReportStatus } from '@/lib/types'

type Tab = 'overview' | 'flags' | 'reports' | 'users' | 'claims' | 'audit'

function useInvalidateAdmin() {
  const queryClient = useQueryClient()
  return () => {
    queryClient.invalidateQueries({ queryKey: ['admin'] })
    queryClient.invalidateQueries({ queryKey: ['reports'] })
  }
}

function LoadingRows() {
  return <div className="space-y-2">{[0, 1, 2].map((i) => <Skeleton key={i} className="h-16 w-full rounded-xl" />)}</div>
}

function Overview() {
  const stats = useQuery({ queryKey: ['admin', 'stats'], queryFn: api.admin.stats })
  if (stats.isPending) return <LoadingRows />
  if (stats.isError) return <ErrorState error={stats.error} onRetry={() => stats.refetch()} />
  const s = stats.data
  const totalReports = s.lostReports + s.foundReports
  const tiles: [string, string | number, string?][] = [
    ['Open flags', s.openFlags, s.openFlags > 0 ? 'Needs review' : undefined],
    ['Pending claims', s.pendingClaims],
    ['Handovers in progress', s.pendingHandovers],
    ['Items returned', s.recoveries],
    ['Active lost / found', `${s.activeLost} / ${s.activeFound}`],
    ['Avg. time to return', s.averageHoursToRecovery === null ? '—' : `${s.averageHoursToRecovery} h`],
    ['Registered users', s.users, s.suspendedUsers > 0 ? `${s.suspendedUsers} suspended` : undefined],
    ['Rejected claims', s.rejectedClaims],
  ]
  return (
    <div className="space-y-6">
      <div className="grid grid-cols-2 gap-3 lg:grid-cols-4">
        {tiles.map(([label, value, note]) => (
          <Card key={label} className="p-4">
            <p className="font-display text-2xl font-semibold tabular-nums">{value}</p>
            <p className="text-[13px] text-muted-foreground">{label}</p>
            {note && <p className="mt-1 text-xs font-medium text-lost-ink">{note}</p>}
          </Card>
        ))}
      </div>
      <div className="grid gap-6 lg:grid-cols-[1.5fr_1fr]">
        <Card>
          <CardHeader><CardTitle>Activity, last 8 weeks</CardTitle></CardHeader>
          <CardContent><WeeklyChart data={s.weekly} /></CardContent>
        </Card>
        <Card>
          <CardHeader><CardTitle>Reports by category</CardTitle></CardHeader>
          <CardContent>
            {s.categories.length === 0 ? (
              <p className="text-sm text-muted-foreground">No reports yet.</p>
            ) : (
              <table className="w-full text-sm">
                <thead>
                  <tr className="border-b text-left text-xs text-muted-foreground">
                    <th className="pb-2 font-medium">Category</th>
                    <th className="pb-2 text-right font-medium">Lost</th>
                    <th className="pb-2 text-right font-medium">Found</th>
                  </tr>
                </thead>
                <tbody>
                  {s.categories.map((c) => (
                    <tr key={c.category} className="border-b last:border-0">
                      <td className="py-2">{CATEGORY_LABELS[c.category]}</td>
                      <td className="py-2 text-right tabular-nums">{c.lost}</td>
                      <td className="py-2 text-right tabular-nums">{c.found}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            )}
            <p className="mt-3 text-xs text-muted-foreground">{totalReports} reports in total, including closed and archived.</p>
          </CardContent>
        </Card>
      </div>
      <p className="text-xs text-muted-foreground">All figures are computed from the database when this page loads.</p>
    </div>
  )
}

function Flags() {
  const [status, setStatus] = useState<FlagStatus>('OPEN')
  const [page, setPage] = useState(0)
  const invalidate = useInvalidateAdmin()
  const flags = useQuery({ queryKey: ['admin', 'flags', status, page], queryFn: () => api.admin.flags(status, page), placeholderData: keepPreviousData })
  return (
    <div>
      <Tabs value={status} onValueChange={(v) => { setStatus(v as FlagStatus); setPage(0) }} className="mb-4">
        <TabsList>
          <TabsTrigger value="OPEN">Open</TabsTrigger>
          <TabsTrigger value="RESOLVED">Resolved</TabsTrigger>
          <TabsTrigger value="DISMISSED">Dismissed</TabsTrigger>
        </TabsList>
      </Tabs>
      {flags.isPending ? <LoadingRows /> : flags.isError ? <ErrorState error={flags.error} /> : flags.data.content.length === 0 ? (
        <EmptyState icon={Flag} title={status === 'OPEN' ? 'No open flags' : 'Nothing here'} description="Community reports about listings show up here." />
      ) : (
        <div className="space-y-3">
          {flags.data.content.map((f) => (
            <Card key={f.id}>
              <CardContent className="flex flex-col gap-4 pt-5 md:flex-row md:items-start">
                <div className="min-w-0 flex-1 space-y-3">
                  <Link to={`/items/${f.report.id}`} className="block rounded-lg hover:bg-secondary/60"><ItemRow report={f.report} /></Link>
                  <div className="flex flex-wrap items-center gap-2 text-[13px]">
                    <Badge variant="danger">{FLAG_REASON_LABELS[f.reason]}</Badge>
                    <span className="text-muted-foreground">flagged by {f.reporterName} · posted by {f.reportOwnerName} · {timeAgo(f.createdAt)}</span>
                  </div>
                  {f.details && <p className="rounded-lg bg-secondary/60 p-3 text-sm">“{f.details}”</p>}
                  {f.resolutionNote && <p className="text-[13px] text-muted-foreground">Outcome: {f.resolutionNote}</p>}
                </div>
                {f.status === 'OPEN' && (
                  <div className="flex shrink-0 gap-2">
                    <ActionDialog
                      trigger={<Button variant="destructive" size="sm"><Trash2 />Remove listing</Button>}
                      title="Remove this listing?"
                      description="It disappears from public view, open flags on it are resolved, pending claims are declined and the owner is notified."
                      confirmLabel="Remove listing"
                      confirmVariant="destructive"
                      note={{ label: 'Reason (shown to the owner)', required: true, placeholder: 'e.g. Advertising is not allowed on FindBack.' }}
                      onConfirm={async (reason) => {
                        await api.admin.removeReport(f.report.id, reason)
                        invalidate()
                        toast.success('Listing removed')
                      }}
                    />
                    <ActionDialog
                      trigger={<Button variant="outline" size="sm">Dismiss</Button>}
                      title="Dismiss this flag?"
                      description="The listing stays up. Use this when the report is fine."
                      confirmLabel="Dismiss flag"
                      note={{ label: 'Note' }}
                      onConfirm={async (note) => {
                        await api.admin.dismissFlag(f.id, note || undefined)
                        invalidate()
                        toast.success('Flag dismissed')
                      }}
                    />
                  </div>
                )}
              </CardContent>
            </Card>
          ))}
          <Pagination page={flags.data.page} totalPages={flags.data.totalPages} onChange={setPage} />
        </div>
      )}
    </div>
  )
}

function Reports() {
  const [status, setStatus] = useState<ReportStatus | ''>('')
  const [page, setPage] = useState(0)
  const invalidate = useInvalidateAdmin()
  const reports = useQuery({
    queryKey: ['admin', 'reports', status, page],
    queryFn: () => api.admin.reports(status || undefined, page),
    placeholderData: keepPreviousData,
  })
  return (
    <div>
      <div className="mb-4 max-w-xs">
        <label htmlFor="admin-status" className="sr-only">Status</label>
        <NativeSelect id="admin-status" value={status} onChange={(e) => { setStatus(e.target.value as ReportStatus | ''); setPage(0) }}>
          <option value="">All statuses</option>
          {(Object.keys(STATUS_LABELS) as ReportStatus[]).map((s) => <option key={s} value={s}>{STATUS_LABELS[s]}</option>)}
        </NativeSelect>
      </div>
      {reports.isPending ? <LoadingRows /> : reports.isError ? <ErrorState error={reports.error} /> : (
        <Card className="divide-y">
          {reports.data.content.length === 0 && <p className="p-6 text-center text-sm text-muted-foreground">No reports.</p>}
          {reports.data.content.map(({ report: r, ownerName, statusNote }) => (
            <div key={r.id} className="flex flex-col gap-3 p-4 md:flex-row md:items-center">
              <Link to={`/items/${r.id}`} className="min-w-0 flex-1 rounded-lg hover:opacity-80"><ItemRow report={r} /></Link>
              <div className="flex flex-wrap items-center gap-2 text-[13px]">
                <TypeBadge type={r.type} />
                <StatusBadge status={r.status} />
                <span className="text-muted-foreground">by {ownerName}</span>
                {statusNote && r.status === 'REMOVED' && <span className="text-muted-foreground">· {statusNote}</span>}
              </div>
              <div className="flex shrink-0 gap-2">
                {r.status === 'REMOVED' ? (
                  <Button
                    variant="outline"
                    size="sm"
                    onClick={async () => {
                      try {
                        await api.admin.restoreReport(r.id)
                        invalidate()
                        toast.success('Listing restored')
                      } catch (e) {
                        toast.error(e instanceof Error ? e.message : 'Could not restore')
                      }
                    }}
                  >
                    <RotateCcw />Restore
                  </Button>
                ) : (
                  <ActionDialog
                    trigger={<Button variant="ghost" size="sm" className="text-destructive"><Trash2 />Remove</Button>}
                    title="Remove this listing?"
                    description="Hidden from public view; pending claims are declined and the owner is notified. Listings in an active handover cannot be removed."
                    confirmLabel="Remove"
                    confirmVariant="destructive"
                    note={{ label: 'Reason (shown to the owner)', required: true }}
                    onConfirm={async (reason) => {
                      await api.admin.removeReport(r.id, reason)
                      invalidate()
                      toast.success('Listing removed')
                    }}
                  />
                )}
              </div>
            </div>
          ))}
        </Card>
      )}
      {reports.data && <Pagination page={reports.data.page} totalPages={reports.data.totalPages} onChange={setPage} />}
    </div>
  )
}

function Users() {
  const { user: me } = useAuth()
  const [q, setQ] = useState('')
  const [query, setQuery] = useState('')
  const [page, setPage] = useState(0)
  const invalidate = useInvalidateAdmin()
  const users = useQuery({ queryKey: ['admin', 'users', query, page], queryFn: () => api.admin.users(query || undefined, page), placeholderData: keepPreviousData })
  return (
    <div>
      <form
        className="mb-4 flex max-w-md gap-2"
        onSubmit={(e) => {
          e.preventDefault()
          setQuery(q.trim())
          setPage(0)
        }}
      >
        <div className="relative flex-1">
          <Search className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-muted-foreground" />
          <Input aria-label="Search users" placeholder="Name or email" value={q} onChange={(e) => setQ(e.target.value)} className="pl-9" />
        </div>
        <Button type="submit" variant="outline">Search</Button>
      </form>
      {users.isPending ? <LoadingRows /> : users.isError ? <ErrorState error={users.error} /> : (
        <Card className="overflow-x-auto">
          <table className="w-full min-w-[640px] text-sm">
            <thead>
              <tr className="border-b text-left text-xs text-muted-foreground">
                <th className="p-3 font-medium">User</th>
                <th className="p-3 font-medium">Joined</th>
                <th className="p-3 font-medium">Last sign-in</th>
                <th className="p-3 font-medium">Status</th>
                <th className="p-3"><span className="sr-only">Actions</span></th>
              </tr>
            </thead>
            <tbody>
              {users.data.content.map((u) => (
                <tr key={u.id} className="border-b last:border-0">
                  <td className="p-3">
                    <p className="font-medium">{u.displayName}{u.role === 'ADMIN' && <Badge variant="found" className="ml-2">Moderator</Badge>}</p>
                    <p className="text-xs text-muted-foreground">{u.email}</p>
                  </td>
                  <td className="p-3 text-muted-foreground">{timeAgo(u.createdAt)}</td>
                  <td className="p-3 text-muted-foreground">{u.lastLoginAt ? timeAgo(u.lastLoginAt) : 'Never'}</td>
                  <td className="p-3">
                    {u.status === 'SUSPENDED' ? (
                      <span title={u.suspensionReason ?? undefined}><Badge variant="danger"><Ban />Suspended</Badge></span>
                    ) : (
                      <Badge variant="success"><CheckCircle2 />Active</Badge>
                    )}
                  </td>
                  <td className="p-3 text-right">
                    {u.role !== 'ADMIN' && u.id !== me?.id && (u.status === 'SUSPENDED' ? (
                      <Button
                        size="sm"
                        variant="outline"
                        onClick={async () => {
                          await api.admin.reinstate(u.id)
                          invalidate()
                          toast.success(`${u.displayName} reinstated`)
                        }}
                      >
                        <UserCheck />Reinstate
                      </Button>
                    ) : (
                      <ActionDialog
                        trigger={<Button size="sm" variant="ghost" className="text-destructive"><ShieldOff />Suspend</Button>}
                        title={`Suspend ${u.displayName}?`}
                        description="They are signed out immediately and cannot sign in until reinstated. Their listings stay as they are."
                        confirmLabel="Suspend account"
                        confirmVariant="destructive"
                        note={{ label: 'Reason', required: true }}
                        onConfirm={async (reason) => {
                          await api.admin.suspend(u.id, reason)
                          invalidate()
                          toast.success(`${u.displayName} suspended`)
                        }}
                      />
                    ))}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </Card>
      )}
      {users.data && <Pagination page={users.data.page} totalPages={users.data.totalPages} onChange={setPage} />}
    </div>
  )
}

function Claims() {
  const [status, setStatus] = useState<ClaimStatus>('APPROVED')
  const [page, setPage] = useState(0)
  const invalidate = useInvalidateAdmin()
  const claims = useQuery({ queryKey: ['admin', 'claims', status, page], queryFn: () => api.admin.claims(status, page), placeholderData: keepPreviousData })
  return (
    <div>
      <div className="mb-4 flex flex-wrap items-center gap-3">
        <Tabs value={status} onValueChange={(v) => { setStatus(v as ClaimStatus); setPage(0) }}>
          <TabsList>
            <TabsTrigger value="APPROVED">Approved</TabsTrigger>
            <TabsTrigger value="PENDING">Pending</TabsTrigger>
            <TabsTrigger value="REJECTED">Declined</TabsTrigger>
          </TabsList>
        </Tabs>
        <p className="text-[13px] text-muted-foreground">Disputes usually concern approved claims. Revoking one puts the item back up for claims.</p>
      </div>
      {claims.isPending ? <LoadingRows /> : claims.isError ? <ErrorState error={claims.error} /> : claims.data.content.length === 0 ? (
        <EmptyState icon={Eye} title="No claims here" />
      ) : (
        <Card className="divide-y">
          {claims.data.content.map((c) => (
            <div key={c.id} className="flex flex-col gap-3 p-4 md:flex-row md:items-center">
              <Link to={`/claims/${c.id}`} className="min-w-0 flex-1 rounded-lg hover:opacity-80"><ItemRow report={c.item} /></Link>
              <div className="flex flex-wrap items-center gap-2 text-[13px]">
                <ClaimStatusBadge status={c.status} handoverComplete={c.handoverComplete} />
                <span className="text-muted-foreground">{c.claimantName} ← {c.finderName} · {timeAgo(c.updatedAt)}</span>
              </div>
              {c.status === 'APPROVED' && !c.handoverComplete && (
                <ActionDialog
                  trigger={<Button size="sm" variant="outline"><Undo2 />Revoke approval</Button>}
                  title="Revoke this approval?"
                  description="The claim is marked not approved, the handover is cancelled and the item accepts claims again. Both people are notified."
                  confirmLabel="Revoke"
                  confirmVariant="destructive"
                  note={{ label: 'Reason (shown to both parties)', required: true }}
                  onConfirm={async (reason) => {
                    await api.admin.revokeClaim(c.id, reason)
                    invalidate()
                    toast.success('Approval revoked')
                  }}
                />
              )}
            </div>
          ))}
        </Card>
      )}
      {claims.data && <Pagination page={claims.data.page} totalPages={claims.data.totalPages} onChange={setPage} />}
    </div>
  )
}

function Audit() {
  const [page, setPage] = useState(0)
  const audit = useQuery({ queryKey: ['admin', 'audit', page], queryFn: () => api.admin.audit(page), placeholderData: keepPreviousData })
  if (audit.isPending) return <LoadingRows />
  if (audit.isError) return <ErrorState error={audit.error} />
  return (
    <div>
      <Card className="overflow-x-auto">
        <table className="w-full min-w-[640px] text-sm">
          <thead>
            <tr className="border-b text-left text-xs text-muted-foreground">
              <th className="p-3 font-medium">When</th>
              <th className="p-3 font-medium">Who</th>
              <th className="p-3 font-medium">Action</th>
              <th className="p-3 font-medium">Target</th>
              <th className="p-3 font-medium">Details</th>
            </tr>
          </thead>
          <tbody>
            {audit.data.content.map((e) => (
              <tr key={e.id} className="border-b last:border-0">
                <td className="p-3 whitespace-nowrap text-muted-foreground">{formatDateTime(e.createdAt)}</td>
                <td className="p-3">{e.actorName}</td>
                <td className="p-3"><code className="rounded bg-secondary px-1.5 py-0.5 text-xs">{e.action}</code></td>
                <td className="p-3 text-muted-foreground">
                  {e.targetType === 'REPORT' && e.targetId ? <Link className="text-primary hover:underline" to={`/items/${e.targetId}`}>Report #{e.targetId}</Link>
                    : e.targetType === 'CLAIM' && e.targetId ? <Link className="text-primary hover:underline" to={`/claims/${e.targetId}`}>Claim #{e.targetId}</Link>
                      : `${e.targetType.toLowerCase()} #${e.targetId ?? '—'}`}
                </td>
                <td className="max-w-xs truncate p-3 text-muted-foreground" title={e.details ?? undefined}>{e.details ?? '—'}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </Card>
      <Pagination page={audit.data.page} totalPages={audit.data.totalPages} onChange={setPage} />
    </div>
  )
}

const TABS: { value: Tab; label: string }[] = [
  { value: 'overview', label: 'Overview' },
  { value: 'flags', label: 'Flags' },
  { value: 'reports', label: 'Listings' },
  { value: 'claims', label: 'Claims' },
  { value: 'users', label: 'Users' },
  { value: 'audit', label: 'Audit log' },
]

export default function AdminPage() {
  const [params, setParams] = useSearchParams()
  const tab = (TABS.find((t) => t.value === params.get('tab'))?.value ?? 'overview') as Tab
  return (
    <div className="mx-auto max-w-6xl px-4 py-8 sm:px-6 sm:py-10">
      <PageHeader title="Moderation" description="Keep listings trustworthy, resolve disputes and review account activity. Every action is recorded in the audit log." />
      <div className="-mx-4 mb-6 overflow-x-auto px-4">
        <Tabs value={tab} onValueChange={(v) => setParams(v === 'overview' ? {} : { tab: v })}>
          <TabsList>
            {TABS.map((t) => <TabsTrigger key={t.value} value={t.value}>{t.label}</TabsTrigger>)}
          </TabsList>
        </Tabs>
      </div>
      {tab === 'overview' && <Overview />}
      {tab === 'flags' && <Flags />}
      {tab === 'reports' && <Reports />}
      {tab === 'claims' && <Claims />}
      {tab === 'users' && <Users />}
      {tab === 'audit' && <Audit />}
    </div>
  )
}
