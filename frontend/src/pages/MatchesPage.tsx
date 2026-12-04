import { useState } from 'react'
import { Link, useParams, useSearchParams } from 'react-router'
import { useQuery } from '@tanstack/react-query'
import { ArrowLeft, Check, ChevronDown, CircleHelp, Info, PartyPopper, SearchCheck, X } from 'lucide-react'
import { ItemImage } from '@/components/CategoryIcon'
import { TierBadge, TypeBadge } from '@/components/StatusBadge'
import { EmptyState, ErrorState } from '@/components/States'
import { Button } from '@/components/ui/button'
import { Card } from '@/components/ui/card'
import { Skeleton } from '@/components/ui/skeleton'
import { api } from '@/lib/api'
import { formatOccurred, percent } from '@/lib/format'
import type { Match, MatchComponents, ReportDetail } from '@/lib/types'
import { cn } from '@/lib/utils'

const COMPONENTS: { key: keyof Omit<MatchComponents, 'categoryFactor'>; label: string; weight: number }[] = [
  { key: 'text', label: 'Description', weight: 35 },
  { key: 'location', label: 'Location', weight: 25 },
  { key: 'time', label: 'Time', weight: 20 },
  { key: 'attributes', label: 'Colour & brand', weight: 20 },
]

function ScoreBreakdown({ components }: { components: MatchComponents }) {
  return (
    <div className="space-y-2.5">
      {COMPONENTS.map((c) => (
        <div key={c.key} className="grid grid-cols-[110px_1fr_36px] items-center gap-3 text-[13px]">
          <span className="text-muted-foreground">{c.label} <span className="text-xs opacity-70">×{c.weight}%</span></span>
          <span className="h-1.5 overflow-hidden rounded-full bg-secondary" role="img" aria-label={`${c.label} similarity ${percent(components[c.key])} out of 100`}>
            <span className="block h-full rounded-full bg-primary" style={{ width: `${components[c.key] * 100}%` }} />
          </span>
          <span className="text-right tabular-nums">{percent(components[c.key])}</span>
        </div>
      ))}
      {components.categoryFactor < 1 && (
        <p className="text-xs text-muted-foreground">Related (not identical) category: score multiplied by {components.categoryFactor}.</p>
      )}
    </div>
  )
}

function Reasons({ icon: Icon, items, tone }: { icon: typeof Check; items: string[]; tone: string }) {
  if (items.length === 0) return null
  return (
    <ul className="space-y-1.5">
      {items.map((m) => (
        <li key={m} className="flex gap-2 text-[13px]">
          <Icon className={cn('mt-0.5 size-3.5 shrink-0', tone)} />
          <span>{m}</span>
        </li>
      ))}
    </ul>
  )
}

function MatchCard({ match, rank, source }: { match: Match; rank: number; source: ReportDetail }) {
  const [open, setOpen] = useState(rank === 1)
  const r = match.report
  const canClaim = source.type === 'LOST' && r.type === 'FOUND' && r.status === 'ACTIVE'
  return (
    <Card className="overflow-hidden">
      <div className="flex flex-wrap gap-4 p-4 sm:flex-nowrap sm:p-5">
        <ItemImage photoUrl={r.photoUrl} category={r.category} type={r.type} title={r.title} className="size-16 shrink-0 rounded-xl sm:h-24 sm:w-32" iconClassName="size-6 sm:size-8" />
        <div className="min-w-0 flex-1 basis-[calc(100%-5rem)] sm:basis-auto">
          <div className="flex flex-wrap items-center gap-2">
            <TierBadge tier={match.tier} label={match.tierLabel} />
            <TypeBadge type={r.type} />
          </div>
          <h3 className="mt-2 font-sans text-base font-semibold">
            <Link to={`/items/${r.id}`} className="hover:underline">{r.title}</Link>
          </h3>
          <p className="text-[13px] text-muted-foreground">{r.location.name} · {formatOccurred(r.occurredAt, r.timeKnown)}</p>
          <p className="mt-2 text-sm">{match.summary}</p>
        </div>
        <div className="flex w-full shrink-0 flex-row items-center justify-between gap-3 border-t pt-3 sm:w-auto sm:flex-col sm:items-end sm:border-0 sm:pt-0">
          <div className="text-right">
            <p className="font-display text-3xl font-semibold tabular-nums">{percent(match.score)}</p>
            <p className="text-xs text-muted-foreground">match score</p>
          </div>
          {canClaim ? (
            <Button size="sm" asChild><Link to={`/items/${r.id}/claim?lost=${source.id}`}>This is mine</Link></Button>
          ) : (
            <Button size="sm" variant="outline" asChild><Link to={`/items/${r.id}`}>View</Link></Button>
          )}
        </div>
      </div>
      <button
        type="button"
        onClick={() => setOpen((o) => !o)}
        aria-expanded={open}
        className="flex w-full items-center justify-between border-t bg-secondary/40 px-5 py-2.5 text-[13px] font-medium hover:bg-secondary"
      >
        Why this was suggested
        <ChevronDown className={cn('size-4 transition', open && 'rotate-180')} />
      </button>
      {open && (
        <div className="grid gap-6 border-t px-5 py-4 md:grid-cols-2">
          <ScoreBreakdown components={match.components} />
          <div className="space-y-3">
            <Reasons icon={Check} items={match.matching} tone="text-success" />
            <Reasons icon={X} items={match.conflicting} tone="text-destructive" />
            <Reasons icon={CircleHelp} items={match.unknown} tone="text-muted-foreground" />
          </div>
        </div>
      )}
    </Card>
  )
}

export default function MatchesPage() {
  const { id } = useParams()
  const reportId = Number(id)
  const [params] = useSearchParams()
  const isNew = params.get('new') === '1'
  const report = useQuery({ queryKey: ['report', reportId], queryFn: () => api.reports.get(reportId) })
  const matches = useQuery({ queryKey: ['matches', reportId], queryFn: () => api.reports.matches(reportId), enabled: report.isSuccess })

  if (report.isError) return <div className="mx-auto max-w-lg px-4 py-16"><ErrorState error={report.error} /></div>
  const source = report.data
  const opposite = source?.type === 'LOST' ? 'found' : 'lost'

  return (
    <div className="mx-auto max-w-4xl px-4 py-8 sm:px-6 sm:py-10">
      <Button variant="ghost" size="sm" asChild className="-ml-2 mb-4 text-muted-foreground">
        <Link to={`/items/${reportId}`}><ArrowLeft />Back to report</Link>
      </Button>
      {isNew && (
        <div className="mb-6 flex items-start gap-3 rounded-xl border border-primary/25 bg-accent/60 p-4">
          <PartyPopper className="mt-0.5 size-5 shrink-0 text-primary" />
          <div className="text-sm">
            <p className="font-medium">Your report is live.</p>
            <p className="text-muted-foreground">
              We checked it against every active {opposite} report. New reports are checked automatically and you'll get a notification for strong matches.
            </p>
          </div>
        </div>
      )}
      <div className="mb-6">
        <h1 className="text-2xl font-semibold sm:text-3xl">Suggested matches</h1>
        {source ? (
          <p className="mt-1.5 text-muted-foreground">For your {source.type === 'LOST' ? 'lost' : 'found'} report “{source.title}”</p>
        ) : (
          <Skeleton className="mt-2 h-5 w-72" />
        )}
      </div>

      <div className="mb-6 flex gap-3 rounded-xl border bg-card p-4 text-[13px] text-muted-foreground">
        <Info className="mt-0.5 size-4 shrink-0" />
        <p>
          Scores rank how closely two reports agree on description (35%), location (25%), time (20%) and colour/brand (20%).
          They are a similarity ranking, <strong className="font-medium text-foreground">not the probability</strong> that an item is yours —
          ownership is always confirmed by the finder.
        </p>
      </div>

      {matches.isPending ? (
        <div className="space-y-4">{[0, 1, 2].map((i) => <Skeleton key={i} className="h-36 w-full rounded-xl" />)}</div>
      ) : matches.isError ? (
        <ErrorState error={matches.error} onRetry={() => matches.refetch()} />
      ) : matches.data.length === 0 ? (
        <EmptyState
          icon={SearchCheck}
          title="No likely matches yet"
          description={`Nothing among the active ${opposite} reports looks close enough. We'll notify you as soon as a new report matches.`}
          action={<Button variant="outline" asChild><Link to={`/browse?type=${opposite.toUpperCase()}`}>Browse {opposite} items yourself</Link></Button>}
        />
      ) : (
        <ol className="space-y-4">
          {matches.data.map((m, i) => (
            <li key={m.report.id}><MatchCard match={m} rank={i + 1} source={source!} /></li>
          ))}
        </ol>
      )}
    </div>
  )
}
