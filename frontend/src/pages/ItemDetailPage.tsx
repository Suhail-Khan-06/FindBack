import { useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { toast } from 'sonner'
import {
  Archive, ArrowLeft, CalendarDays, CheckCircle2, ChevronRight, Clock, Flag, Lock, MapPin, Pencil, RotateCcw,
  ShieldCheck, Sparkles, Tag, User as UserIcon, XCircle,
} from 'lucide-react'
import { ActionDialog } from '@/components/ActionDialog'
import { ItemImage } from '@/components/CategoryIcon'
import { ClaimStatusBadge, StatusBadge, TypeBadge } from '@/components/StatusBadge'
import { EmptyState, ErrorState } from '@/components/States'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card'
import { NativeSelect } from '@/components/ui/input'
import { Skeleton } from '@/components/ui/skeleton'
import { api, ApiError } from '@/lib/api'
import { useAuth } from '@/lib/auth-context'
import {
  CATEGORY_LABELS, COLOR_LABELS, COLOR_SWATCHES, FLAG_REASON_LABELS, formatDateTime, formatOccurred, timeAgo,
} from '@/lib/format'
import type { FlagReason, ReportDetail } from '@/lib/types'

function DetailSkeleton() {
  return (
    <div className="mx-auto grid max-w-6xl gap-8 px-4 py-8 sm:px-6 lg:grid-cols-[1.1fr_1fr]">
      <Skeleton className="aspect-[4/3] rounded-2xl" />
      <div className="space-y-4">
        <Skeleton className="h-5 w-24" />
        <Skeleton className="h-9 w-3/4" />
        <Skeleton className="h-24 w-full" />
        <Skeleton className="h-32 w-full" />
      </div>
    </div>
  )
}

function Fact({ icon: Icon, label, children }: { icon: typeof MapPin; label: string; children: React.ReactNode }) {
  return (
    <div className="flex gap-3">
      <Icon className="mt-0.5 size-4 shrink-0 text-muted-foreground" />
      <div className="min-w-0">
        <dt className="text-xs text-muted-foreground">{label}</dt>
        <dd className="text-[15px]">{children}</dd>
      </div>
    </div>
  )
}

function FlagDialog({ report }: { report: ReportDetail }) {
  const [reason, setReason] = useState<FlagReason>('SPAM')
  return (
    <ActionDialog
      trigger={<Button variant="ghost" size="sm" className="text-muted-foreground"><Flag />Report a problem</Button>}
      title="Report this listing"
      description="Moderators review every report. The person who posted it won't see who flagged it."
      confirmLabel="Send to moderators"
      note={{ label: 'Details', placeholder: 'What is wrong with this listing?', maxLength: 500 }}
      onConfirm={async (details) => {
        await api.reports.flag(report.id, reason, details || undefined)
        toast.success('Thanks — a moderator will take a look.')
      }}
    >
      <div className="space-y-1.5">
        <label htmlFor="flag-reason" className="text-sm font-medium">Reason</label>
        <NativeSelect id="flag-reason" value={reason} onChange={(e) => setReason(e.target.value as FlagReason)}>
          {(Object.keys(FLAG_REASON_LABELS) as FlagReason[]).map((r) => (
            <option key={r} value={r}>{FLAG_REASON_LABELS[r]}</option>
          ))}
        </NativeSelect>
      </div>
    </ActionDialog>
  )
}

function OwnerPanel({ report }: { report: ReportDetail }) {
  const queryClient = useQueryClient()
  const navigate = useNavigate()
  const refresh = (updated: ReportDetail) => {
    queryClient.setQueryData(['report', report.id], updated)
    queryClient.invalidateQueries({ queryKey: ['reports'] })
    queryClient.invalidateQueries({ queryKey: ['dashboard'] })
  }
  const reopen = useMutation({ mutationFn: () => api.reports.reopen(report.id), onSuccess: refresh })
  const isActive = report.status === 'ACTIVE'

  return (
    <Card className="border-primary/25 bg-accent/40">
      <CardHeader className="pb-2">
        <CardTitle className="flex items-center gap-2 text-sm"><UserIcon className="size-4" />This is your report</CardTitle>
      </CardHeader>
      <CardContent className="space-y-4">
        {isActive && (
          <Button asChild className="w-full justify-between" size="lg">
            <Link to={`/items/${report.id}/matches`}>
              <span className="flex items-center gap-2"><Sparkles />See suggested matches</span>
              <ChevronRight />
            </Link>
          </Button>
        )}
        <div className="flex flex-wrap gap-2">
          {isActive && (
            <Button variant="outline" size="sm" asChild><Link to={`/items/${report.id}/edit`}><Pencil />Edit</Link></Button>
          )}
          {isActive && (
            <ActionDialog
              trigger={<Button variant="outline" size="sm"><CheckCircle2 />Close report</Button>}
              title="Close this report?"
              description={report.type === 'LOST'
                ? 'Close it if you got the item back some other way or no longer need help. You can reopen it later.'
                : 'Close it if you handed the item to campus security or it is no longer with you. You can reopen it later.'}
              confirmLabel="Close report"
              note={{ label: 'Note for your records', placeholder: 'e.g. Handed to the security office' }}
              onConfirm={async (note) => {
                refresh(await api.reports.close(report.id, note || undefined))
                toast.success('Report closed')
              }}
            />
          )}
          {report.status === 'CLOSED' && (
            <Button variant="outline" size="sm" disabled={reopen.isPending} onClick={() => reopen.mutate()}>
              <RotateCcw />Reopen
            </Button>
          )}
          {(report.status === 'CLOSED' || report.status === 'RETURNED') && (
            <ActionDialog
              trigger={<Button variant="outline" size="sm"><Archive />Archive</Button>}
              title="Archive this report?"
              description="Archived reports are hidden from your active list. This cannot be undone."
              confirmLabel="Archive"
              onConfirm={async () => {
                refresh(await api.reports.archive(report.id))
                toast.success('Report archived')
                navigate('/dashboard')
              }}
            />
          )}
        </div>
        {(report.verificationQuestion || report.privateNotes) && (
          <div className="space-y-3 rounded-lg border bg-card p-3.5 text-sm">
            <p className="flex items-center gap-1.5 text-xs font-medium text-muted-foreground"><Lock className="size-3.5" />Only you can see this</p>
            {report.type === 'FOUND' && report.verificationQuestion && (
              <div>
                <p className="text-xs text-muted-foreground">Verification question</p>
                <p>{report.verificationQuestion}</p>
              </div>
            )}
            {report.privateNotes && (
              <div>
                <p className="text-xs text-muted-foreground">{report.type === 'FOUND' ? 'Expected answer / private notes' : 'Private notes'}</p>
                <p className="whitespace-pre-line">{report.privateNotes}</p>
              </div>
            )}
          </div>
        )}
        {report.statusNote && <p className="text-sm text-muted-foreground">Note: {report.statusNote}</p>}
      </CardContent>
    </Card>
  )
}

function ClaimsForFinder({ reportId }: { reportId: number }) {
  const claims = useQuery({ queryKey: ['claims', 'report', reportId], queryFn: () => api.claims.forReport(reportId) })
  return (
    <Card>
      <CardHeader className="pb-2">
        <CardTitle>Ownership claims</CardTitle>
      </CardHeader>
      <CardContent>
        {claims.isPending ? (
          <Skeleton className="h-14 w-full" />
        ) : claims.isError ? (
          <ErrorState error={claims.error} />
        ) : claims.data.length === 0 ? (
          <p className="text-sm text-muted-foreground">No one has claimed this item yet. You'll be notified when someone does.</p>
        ) : (
          <ul className="-mx-2 divide-y">
            {claims.data.map((c) => (
              <li key={c.id}>
                <Link to={`/claims/${c.id}`} className="flex items-center justify-between gap-3 rounded-lg px-2 py-3 hover:bg-secondary">
                  <div>
                    <p className="text-sm font-medium">{c.claimantName}</p>
                    <p className="text-xs text-muted-foreground">Claimed {timeAgo(c.createdAt)}</p>
                  </div>
                  <span className="flex items-center gap-2">
                    <ClaimStatusBadge status={c.status} handoverComplete={c.handoverComplete} />
                    <ChevronRight className="size-4 text-muted-foreground" />
                  </span>
                </Link>
              </li>
            ))}
          </ul>
        )}
      </CardContent>
    </Card>
  )
}

function VisitorPanel({ report }: { report: ReportDetail }) {
  const { user } = useAuth()
  const myClaims = useQuery({ queryKey: ['claims', 'mine'], queryFn: api.claims.mine, enabled: !!user && report.type === 'FOUND' })
  const existing = myClaims.data?.content.find((c) => c.item.id === report.id && (c.status === 'PENDING' || c.status === 'APPROVED'))

  if (!user) {
    return (
      <Card>
        <CardContent className="space-y-3 pt-5">
          <p className="text-sm">
            {report.type === 'FOUND' ? 'Is this yours? Sign in to answer the finder’s question and claim it.' : 'Seen this item? Sign in to report it as found.'}
          </p>
          <Button asChild className="w-full"><Link to={`/login?next=${encodeURIComponent(`/items/${report.id}`)}`}>Sign in to continue</Link></Button>
        </CardContent>
      </Card>
    )
  }
  if (report.type === 'LOST') {
    return (
      <Card>
        <CardContent className="space-y-3 pt-5">
          <p className="text-sm">Found something like this? Report it — FindBack will notify the owner if it matches.</p>
          <Button asChild variant="outline" className="w-full"><Link to="/report/found"><Sparkles />Report a found item</Link></Button>
        </CardContent>
      </Card>
    )
  }
  if (existing) {
    return (
      <Card>
        <CardContent className="flex items-center justify-between gap-3 pt-5">
          <div>
            <p className="text-sm font-medium">You've claimed this item</p>
            <ClaimStatusBadge status={existing.status} handoverComplete={existing.handoverComplete} />
          </div>
          <Button asChild variant="outline"><Link to={`/claims/${existing.id}`}>View claim</Link></Button>
        </CardContent>
      </Card>
    )
  }
  if (report.status !== 'ACTIVE') {
    return (
      <Card>
        <CardContent className="pt-5 text-sm text-muted-foreground">
          {report.status === 'HANDOVER_PENDING'
            ? 'A verified owner is arranging to collect this item, so it is not accepting new claims.'
            : 'This item is no longer accepting claims.'}
        </CardContent>
      </Card>
    )
  }
  return (
    <Card className="border-primary/25">
      <CardContent className="space-y-3 pt-5">
        <div className="flex gap-3">
          <ShieldCheck className="mt-0.5 size-5 shrink-0 text-primary" />
          <p className="text-sm">
            To claim it, you'll answer a private question set by the finder. They review your answer before anything is handed over.
          </p>
        </div>
        <Button asChild size="lg" className="w-full"><Link to={`/items/${report.id}/claim`}>This is mine — start a claim</Link></Button>
      </CardContent>
    </Card>
  )
}

export function ItemDetailPage() {
  const { id } = useParams()
  const reportId = Number(id)
  const { user } = useAuth()
  const report = useQuery({
    queryKey: ['report', reportId],
    queryFn: () => api.reports.get(reportId),
    enabled: Number.isFinite(reportId),
  })

  if (!Number.isFinite(reportId) || (report.error instanceof ApiError && report.error.status === 404)) {
    return (
      <div className="mx-auto max-w-lg px-4 py-16">
        <EmptyState
          icon={XCircle}
          title="This item isn't available"
          description="It may have been removed, archived, or the link is wrong."
          action={<Button asChild><Link to="/browse">Browse items</Link></Button>}
        />
      </div>
    )
  }
  if (report.isPending) return <DetailSkeleton />
  if (report.isError) return <div className="mx-auto max-w-lg px-4 py-16"><ErrorState error={report.error} onRetry={() => report.refetch()} /></div>

  const r = report.data
  const isOwner = r.viewerIsOwner

  return (
    <div className="mx-auto max-w-6xl px-4 py-6 sm:px-6 sm:py-10">
      <Button variant="ghost" size="sm" asChild className="-ml-2 mb-4 text-muted-foreground">
        <Link to={isOwner ? '/dashboard' : '/browse'}><ArrowLeft />{isOwner ? 'Dashboard' : 'Browse'}</Link>
      </Button>
      <div className="grid gap-8 lg:grid-cols-[1.1fr_1fr]">
        <div className="self-start overflow-hidden rounded-2xl border bg-card">
          <ItemImage
            photoUrl={r.photoUrl}
            category={r.category}
            type={r.type}
            title={r.title}
            className="aspect-[4/3] w-full"
            iconClassName="size-20"
          />
        </div>

        <div className="space-y-6">
          <div>
            <div className="flex flex-wrap items-center gap-2">
              <TypeBadge type={r.type} />
              <StatusBadge status={r.status} />
            </div>
            <h1 className="mt-3 text-3xl font-semibold text-balance">{r.title}</h1>
            <p className="mt-1 text-sm text-muted-foreground">
              Reported by {r.reporterName} · {timeAgo(r.createdAt)}
            </p>
          </div>

          <p className="text-[15px] leading-relaxed whitespace-pre-line">{r.description}</p>

          <dl className="grid gap-4 rounded-xl border bg-card p-4 sm:grid-cols-2">
            <Fact icon={Tag} label="Category">{CATEGORY_LABELS[r.category]}{r.brand && <> · {r.brand}</>}</Fact>
            {r.color && (
              <Fact icon={Tag} label="Colour">
                <span className="inline-flex items-center gap-2">
                  <span className="size-3 rounded-full border" style={{ background: COLOR_SWATCHES[r.color] }} />
                  {COLOR_LABELS[r.color]}
                </span>
              </Fact>
            )}
            <Fact icon={MapPin} label={r.type === 'LOST' ? 'Last seen' : 'Found at'}>
              {r.location.name}
              {r.locationDetail && <span className="block text-sm text-muted-foreground">{r.locationDetail}</span>}
            </Fact>
            <Fact icon={CalendarDays} label={r.type === 'LOST' ? 'Lost on' : 'Found on'}>{formatOccurred(r.occurredAt, r.timeKnown)}</Fact>
            {r.resolvedAt && <Fact icon={Clock} label="Resolved">{formatDateTime(r.resolvedAt)}</Fact>}
          </dl>

          {isOwner ? <OwnerPanel report={r} /> : <VisitorPanel report={r} />}
          {(isOwner || user?.role === 'ADMIN') && r.type === 'FOUND' && <ClaimsForFinder reportId={r.id} />}
          {user && !isOwner && r.status === 'ACTIVE' && <FlagDialog report={r} />}
        </div>
      </div>
    </div>
  )
}
