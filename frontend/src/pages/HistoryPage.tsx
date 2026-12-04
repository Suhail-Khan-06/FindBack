import { Link } from 'react-router'
import { useQuery } from '@tanstack/react-query'
import { Clock, HeartHandshake, PackageCheck } from 'lucide-react'
import { ItemImage } from '@/components/CategoryIcon'
import { EmptyState, ErrorState, PageHeader } from '@/components/States'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Card } from '@/components/ui/card'
import { Skeleton } from '@/components/ui/skeleton'
import { api } from '@/lib/api'
import { formatDate } from '@/lib/format'

function duration(hours: number): string {
  if (hours < 1) return 'under an hour'
  if (hours < 48) return `${Math.round(hours)} hours`
  return `${Math.round(hours / 24)} days`
}

export default function HistoryPage() {
  const history = useQuery({ queryKey: ['history'], queryFn: api.me.history })
  const returnedAsFinder = history.data?.filter((h) => h.role === 'FINDER').length ?? 0
  const recovered = history.data?.filter((h) => h.role === 'OWNER').length ?? 0

  return (
    <div className="mx-auto max-w-4xl px-4 py-8 sm:px-6 sm:py-10">
      <PageHeader title="Recovery history" description="Every completed return you were part of, confirmed by both sides." />
      {history.isPending ? (
        <div className="space-y-3">{[0, 1, 2].map((i) => <Skeleton key={i} className="h-24 w-full rounded-xl" />)}</div>
      ) : history.isError ? (
        <ErrorState error={history.error} onRetry={() => history.refetch()} />
      ) : history.data.length === 0 ? (
        <EmptyState
          icon={PackageCheck}
          title="No completed recoveries yet"
          description="When an item is handed over and both people confirm, it will appear here."
          action={<Button variant="outline" asChild><Link to="/browse">Browse found items</Link></Button>}
        />
      ) : (
        <>
          <div className="mb-6 grid grid-cols-2 gap-3">
            <Card className="p-4">
              <p className="font-display text-2xl font-semibold">{recovered}</p>
              <p className="text-[13px] text-muted-foreground">of your items recovered</p>
            </Card>
            <Card className="p-4">
              <p className="font-display text-2xl font-semibold">{returnedAsFinder}</p>
              <p className="text-[13px] text-muted-foreground">items you returned to others</p>
            </Card>
          </div>
          <ol className="space-y-3">
            {history.data.map((h) => (
              <li key={h.claimId}>
                <Link to={`/claims/${h.claimId}`} className="block">
                  <Card className="flex items-center gap-4 p-4 transition hover:shadow-md">
                    <ItemImage photoUrl={h.item.photoUrl} category={h.item.category} type={h.item.type} title={h.item.title} className="size-16 shrink-0 rounded-xl" iconClassName="size-6" />
                    <div className="min-w-0 flex-1">
                      <div className="flex flex-wrap items-center gap-2">
                        {h.role === 'FINDER' ? (
                          <Badge variant="found"><HeartHandshake />You returned it</Badge>
                        ) : (
                          <Badge variant="returned"><PackageCheck />You got it back</Badge>
                        )}
                      </div>
                      <p className="mt-1.5 truncate font-medium">{h.item.title}</p>
                      <p className="text-[13px] text-muted-foreground">
                        {h.role === 'FINDER' ? `Returned to ${h.otherPartyName}` : `Found by ${h.otherPartyName}`} · {formatDate(h.completedAt)}
                      </p>
                    </div>
                    <div className="hidden shrink-0 items-center gap-1.5 text-[13px] text-muted-foreground sm:flex">
                      <Clock className="size-3.5" />Back in {duration(h.hoursToRecovery)}
                    </div>
                  </Card>
                </Link>
              </li>
            ))}
          </ol>
        </>
      )}
    </div>
  )
}
