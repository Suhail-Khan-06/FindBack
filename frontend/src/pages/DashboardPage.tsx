import { useState } from 'react'
import { Link } from 'react-router'
import { useQuery } from '@tanstack/react-query'
import { Bell, ChevronRight, ClipboardList, FileSearch, Handshake, Inbox, PackageCheck, Plus, Sparkles } from 'lucide-react'
import { ItemRow } from '@/components/ItemCard'
import { ClaimStatusBadge, StatusBadge, TypeBadge } from '@/components/StatusBadge'
import { EmptyState, ErrorState, PageHeader } from '@/components/States'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card'
import { Skeleton } from '@/components/ui/skeleton'
import { Tabs, TabsList, TabsTrigger } from '@/components/ui/tabs'
import { api } from '@/lib/api'
import { useAuth } from '@/lib/auth-context'
import { pluralize, timeAgo } from '@/lib/format'
import { cn } from '@/lib/utils'

function Stat({ label, value, icon: Icon, to, highlight }: {
  label: string
  value: number
  icon: typeof Bell
  to?: string
  highlight?: boolean
}) {
  const body = (
    <div className={cn('flex h-full flex-col justify-between rounded-xl border bg-card p-4 transition', to && 'hover:shadow-md', highlight && value > 0 && 'border-lost/40 bg-lost-soft/60')}>
      <Icon className={cn('size-4 text-muted-foreground', highlight && value > 0 && 'text-lost')} />
      <div className="mt-4">
        <p className="font-display text-2xl font-semibold tabular-nums">{value}</p>
        <p className="text-[13px] text-muted-foreground">{label}</p>
      </div>
    </div>
  )
  return to ? <Link to={to} className="rounded-xl">{body}</Link> : body
}

type Group = 'active' | 'resolved' | 'archived'

function MyReports() {
  const [group, setGroup] = useState<Group>('resolved')
  const reports = useQuery({ queryKey: ['reports', 'mine', group], queryFn: () => api.reports.mine(group) })
  return (
    <Card>
      <CardHeader className="flex-row items-center justify-between gap-3 space-y-0">
        <CardTitle>Past reports</CardTitle>
        <Tabs value={group} onValueChange={(v) => setGroup(v as Group)}>
          <TabsList className="h-9">
            <TabsTrigger value="resolved" className="h-7 text-[13px]">Resolved</TabsTrigger>
            <TabsTrigger value="archived" className="h-7 text-[13px]">Archived</TabsTrigger>
          </TabsList>
        </Tabs>
      </CardHeader>
      <CardContent>
        {reports.isPending ? (
          <Skeleton className="h-14 w-full" />
        ) : reports.isError ? (
          <ErrorState error={reports.error} />
        ) : reports.data.content.length === 0 ? (
          <p className="py-4 text-sm text-muted-foreground">Nothing here yet.</p>
        ) : (
          <ul className="-mx-2 divide-y">
            {reports.data.content.map((r) => (
              <li key={r.id}>
                <Link to={`/items/${r.id}`} className="block rounded-lg px-2 py-2.5 hover:bg-secondary/60">
                  <ItemRow report={r}><StatusBadge status={r.status} /></ItemRow>
                </Link>
              </li>
            ))}
          </ul>
        )}
      </CardContent>
    </Card>
  )
}

function MyClaims() {
  const claims = useQuery({ queryKey: ['claims', 'mine'], queryFn: api.claims.mine })
  return (
    <Card>
      <CardHeader><CardTitle>Items you’ve claimed</CardTitle></CardHeader>
      <CardContent>
        {claims.isPending ? (
          <Skeleton className="h-14 w-full" />
        ) : claims.isError ? (
          <ErrorState error={claims.error} />
        ) : claims.data.content.length === 0 ? (
          <p className="py-2 text-sm text-muted-foreground">When you claim a found item, you can follow its progress here.</p>
        ) : (
          <ul className="-mx-2 divide-y">
            {claims.data.content.map((c) => (
              <li key={c.id}>
                <Link to={`/claims/${c.id}`} className="block rounded-lg px-2 py-2.5 hover:bg-secondary/60">
                  <ItemRow report={c.item}><ClaimStatusBadge status={c.status} handoverComplete={c.handoverComplete} /></ItemRow>
                </Link>
              </li>
            ))}
          </ul>
        )}
      </CardContent>
    </Card>
  )
}

export default function DashboardPage() {
  const { user } = useAuth()
  const dashboard = useQuery({ queryKey: ['dashboard'], queryFn: api.me.dashboard, refetchInterval: 60_000 })
  const firstName = user?.displayName.split(' ')[0] ?? ''

  return (
    <div className="mx-auto max-w-6xl px-4 py-8 sm:px-6 sm:py-10">
      <PageHeader
        title={`Hi, ${firstName}`}
        description="Your reports, matches and claims in one place."
        actions={<Button asChild><Link to="/report"><Plus />New report</Link></Button>}
      />

      {dashboard.isError ? (
        <ErrorState error={dashboard.error} onRetry={() => dashboard.refetch()} />
      ) : (
        <>
          <section aria-label="Summary" className="grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-6">
            {dashboard.isPending ? (
              Array.from({ length: 6 }, (_, i) => <Skeleton key={i} className="h-28 rounded-xl" />)
            ) : (
              <>
                <Stat label="Active reports" value={dashboard.data.activeLost + dashboard.data.activeFound} icon={FileSearch} />
                <Stat label="Suggested matches" value={dashboard.data.suggestedMatches} icon={Sparkles} />
                <Stat label="Claims to review" value={dashboard.data.claimsToReview} icon={ClipboardList} highlight />
                <Stat label="Your pending claims" value={dashboard.data.myPendingClaims} icon={Inbox} />
                <Stat label="Handovers in progress" value={dashboard.data.handoversInProgress} icon={Handshake} highlight />
                <Stat label="Items returned" value={dashboard.data.returnedItems} icon={PackageCheck} to="/history" />
              </>
            )}
          </section>

          <div className="mt-8 grid gap-6 lg:grid-cols-[1.4fr_1fr]">
            <div className="space-y-6">
              <Card>
                <CardHeader><CardTitle>Active reports</CardTitle></CardHeader>
                <CardContent>
                  {dashboard.isPending ? (
                    <div className="space-y-3">{[0, 1].map((i) => <Skeleton key={i} className="h-14 w-full" />)}</div>
                  ) : dashboard.data.activeReports.length === 0 ? (
                    <EmptyState
                      icon={FileSearch}
                      title="No active reports"
                      description="Lost or found something? Report it and FindBack will start matching."
                      action={<Button asChild><Link to="/report">Report an item</Link></Button>}
                      className="border-0 bg-transparent py-6"
                    />
                  ) : (
                    <ul className="-mx-2 divide-y">
                      {dashboard.data.activeReports.map(({ report, matchCount, pendingClaims }) => (
                        <li key={report.id} className="flex flex-col gap-2 px-2 py-3 sm:flex-row sm:items-center">
                          <Link to={`/items/${report.id}`} className="min-w-0 flex-1 rounded-lg hover:opacity-80">
                            <ItemRow report={report} />
                          </Link>
                          <div className="flex flex-wrap items-center gap-2 pl-15 sm:pl-0">
                            <TypeBadge type={report.type} />
                            <StatusBadge status={report.status} />
                            {pendingClaims > 0 && (
                              <Badge variant="warning">{pluralize(pendingClaims, 'claim')} to review</Badge>
                            )}
                            {report.status === 'ACTIVE' && (
                              <Button size="sm" variant={matchCount > 0 ? 'default' : 'outline'} asChild>
                                <Link to={`/items/${report.id}/matches`}>
                                  {matchCount > 0 ? pluralize(matchCount, 'match', 'matches') : 'Matches'}
                                  <ChevronRight />
                                </Link>
                              </Button>
                            )}
                          </div>
                        </li>
                      ))}
                    </ul>
                  )}
                </CardContent>
              </Card>
              <MyClaims />
            </div>

            <div className="space-y-6">
              <Card>
                <CardHeader className="flex-row items-center justify-between space-y-0">
                  <CardTitle>Recent activity</CardTitle>
                  <Button variant="ghost" size="sm" asChild><Link to="/inbox">View all</Link></Button>
                </CardHeader>
                <CardContent>
                  {dashboard.isPending ? (
                    <div className="space-y-3">{[0, 1, 2].map((i) => <Skeleton key={i} className="h-10 w-full" />)}</div>
                  ) : dashboard.data.recentActivity.length === 0 ? (
                    <p className="text-sm text-muted-foreground">Notifications about matches and claims will appear here.</p>
                  ) : (
                    <ul className="space-y-1">
                      {dashboard.data.recentActivity.map((n) => (
                        <li key={n.id}>
                          <Link to={n.link ?? '/inbox'} className="flex gap-3 rounded-lg p-2 hover:bg-secondary/60">
                            <span className={cn('mt-1.5 size-2 shrink-0 rounded-full', n.read ? 'bg-transparent' : 'bg-lost')} />
                            <span className="min-w-0">
                              <span className="block text-sm font-medium">{n.title}</span>
                              <span className="block text-xs text-muted-foreground">{timeAgo(n.createdAt)}</span>
                            </span>
                          </Link>
                        </li>
                      ))}
                    </ul>
                  )}
                </CardContent>
              </Card>
              <MyReports />
            </div>
          </div>
        </>
      )}
    </div>
  )
}
