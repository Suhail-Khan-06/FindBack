import { Link } from 'react-router'
import { CalendarDays, MapPin } from 'lucide-react'
import { ItemImage } from '@/components/CategoryIcon'
import { StatusBadge, TypeBadge } from '@/components/StatusBadge'
import { Skeleton } from '@/components/ui/skeleton'
import { CATEGORY_LABELS, formatOccurred } from '@/lib/format'
import type { ReportSummary } from '@/lib/types'

/** Vertical card on tablet/desktop; a compact horizontal row on phones so lists stay scannable. */
export function ItemCard({ report }: { report: ReportSummary }) {
  return (
    <Link
      to={`/items/${report.id}`}
      className="group flex overflow-hidden rounded-xl border bg-card shadow-xs transition hover:-translate-y-0.5 hover:shadow-md focus-visible:outline-2 sm:flex-col"
    >
      <div className="relative w-28 shrink-0 overflow-hidden sm:aspect-[4/3] sm:w-auto">
        <ItemImage
          photoUrl={report.photoUrl}
          category={report.category}
          type={report.type}
          title={report.title}
          className="size-full transition duration-300 group-hover:scale-[1.03]"
          iconClassName="size-7 sm:size-10"
        />
        <div className="absolute top-2.5 left-2.5 hidden gap-1.5 sm:flex">
          <TypeBadge type={report.type} />
          <StatusBadge status={report.status} />
        </div>
      </div>
      <div className="flex min-w-0 flex-1 flex-col gap-1.5 p-3.5 sm:gap-2 sm:p-4">
        <div className="flex flex-wrap gap-1.5 sm:hidden">
          <TypeBadge type={report.type} />
          <StatusBadge status={report.status} />
        </div>
        <div>
          <p className="hidden text-xs font-medium text-muted-foreground sm:block">{CATEGORY_LABELS[report.category]}</p>
          <h3 className="line-clamp-1 font-sans text-[15px] font-semibold sm:mt-0.5">{report.title}</h3>
        </div>
        <p className="hidden text-sm text-muted-foreground sm:line-clamp-2">{report.descriptionPreview}</p>
        <div className="mt-auto flex flex-col gap-1 text-[13px] text-muted-foreground sm:pt-1">
          <span className="flex items-center gap-1.5"><MapPin className="size-3.5 shrink-0" /><span className="truncate">{report.location.name}</span></span>
          <span className="flex items-center gap-1.5"><CalendarDays className="size-3.5 shrink-0" />{formatOccurred(report.occurredAt, report.timeKnown)}</span>
        </div>
      </div>
    </Link>
  )
}

export function ItemCardSkeleton() {
  return (
    <div className="flex overflow-hidden rounded-xl border bg-card sm:block">
      <Skeleton className="w-28 shrink-0 rounded-none sm:aspect-[4/3] sm:w-full" />
      <div className="flex-1 space-y-2.5 p-4">
        <Skeleton className="h-3 w-20" />
        <Skeleton className="h-4 w-3/4" />
        <Skeleton className="h-3 w-full" />
        <Skeleton className="h-3 w-1/2" />
      </div>
    </div>
  )
}

/** Compact horizontal row used in dashboards, claims and matches. */
export function ItemRow({ report, children }: { report: ReportSummary; children?: React.ReactNode }) {
  return (
    <div className="flex items-center gap-3">
      <ItemImage
        photoUrl={report.photoUrl}
        category={report.category}
        type={report.type}
        title={report.title}
        className="size-12 shrink-0 rounded-lg"
        iconClassName="size-5"
      />
      <div className="min-w-0 flex-1">
        <p className="truncate text-sm font-medium">{report.title}</p>
        <p className="truncate text-xs text-muted-foreground">
          {report.location.name} · {formatOccurred(report.occurredAt, report.timeKnown)}
        </p>
      </div>
      {children}
    </div>
  )
}
