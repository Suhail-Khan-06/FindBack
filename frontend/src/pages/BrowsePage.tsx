import { useEffect, useRef, useState } from 'react'
import { Link, useSearchParams } from 'react-router'
import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { PackageSearch, Search, SlidersHorizontal, X } from 'lucide-react'
import { CategoryIcon } from '@/components/CategoryIcon'
import { ItemCard, ItemCardSkeleton } from '@/components/ItemCard'
import { Pagination } from '@/components/Pagination'
import { EmptyState, ErrorState, PageHeader } from '@/components/States'
import { Button } from '@/components/ui/button'
import { Input, NativeSelect } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { Tabs, TabsList, TabsTrigger } from '@/components/ui/tabs'
import { api, type SearchParams } from '@/lib/api'
import { CATEGORIES, CATEGORY_LABELS, campusToday, pluralize } from '@/lib/format'
import type { Category, ReportType, SearchSort } from '@/lib/types'
import { cn } from '@/lib/utils'

const SORTS: Record<SearchSort, string> = {
  NEWEST: 'Newest reports',
  RECENTLY_OCCURRED: 'Most recently lost/found',
  OLDEST: 'Oldest reports',
  RELEVANCE: 'Best keyword match',
}

/** All filters live in the URL, so results are shareable and survive refresh/back navigation. */
function useFilters() {
  const [params, setParams] = useSearchParams()
  const type = params.get('type')
  const filters: SearchParams = {
    type: type === 'LOST' || type === 'FOUND' ? type : undefined,
    q: params.get('q') ?? undefined,
    category: params.getAll('category').filter((c): c is Category => (CATEGORIES as string[]).includes(c)),
    location: params.get('location') ?? undefined,
    from: params.get('from') ?? undefined,
    to: params.get('to') ?? undefined,
    sort: (params.get('sort') as SearchSort | null) ?? undefined,
    page: Number(params.get('page') ?? 0) || 0,
  }
  const update = (patch: Partial<SearchParams>, resetPage = true) => {
    const next = { ...filters, ...patch, ...(resetPage && !('page' in patch) ? { page: 0 } : {}) }
    const p = new URLSearchParams()
    if (next.type) p.set('type', next.type)
    if (next.q) p.set('q', next.q)
    next.category?.forEach((c) => p.append('category', c))
    if (next.location) p.set('location', next.location)
    if (next.from) p.set('from', next.from)
    if (next.to) p.set('to', next.to)
    if (next.sort) p.set('sort', next.sort)
    if (next.page) p.set('page', String(next.page))
    setParams(p, { replace: !('page' in patch) })
  }
  return { filters, update, clear: () => setParams(new URLSearchParams()) }
}

function KeywordBox({ value, onChange }: { value: string; onChange: (q: string) => void }) {
  const [draft, setDraft] = useState(value)
  const [synced, setSynced] = useState(value)
  const onChangeRef = useRef(onChange)
  useEffect(() => {
    onChangeRef.current = onChange
  })
  // Follow external changes (e.g. "Clear filters") without clobbering what the user is typing.
  if (value !== synced) {
    setSynced(value)
    setDraft(value)
  }
  useEffect(() => {
    if (draft.trim() === value) return
    const t = setTimeout(() => onChangeRef.current(draft.trim()), 350)
    return () => clearTimeout(t)
  }, [draft, value])
  return (
    <div className="relative flex-1">
      <Search className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-muted-foreground" />
      <Input
        type="search"
        aria-label="Search by keyword"
        placeholder="Search by keyword, brand or colour"
        value={draft}
        onChange={(e) => setDraft(e.target.value)}
        className="h-11 pl-9"
        maxLength={100}
      />
    </div>
  )
}

export function BrowsePage() {
  const { filters, update, clear } = useFilters()
  const [showFilters, setShowFilters] = useState(false)
  const locations = useQuery({ queryKey: ['locations'], queryFn: api.meta.locations, staleTime: Infinity })
  const results = useQuery({
    queryKey: ['reports', 'search', filters],
    queryFn: () => api.reports.search({ ...filters, size: 12 }),
    placeholderData: keepPreviousData,
  })
  const activeFilterCount =
    (filters.category?.length ?? 0) + (filters.location ? 1 : 0) + (filters.from ? 1 : 0) + (filters.to ? 1 : 0)
  const hasAnyFilter = activeFilterCount > 0 || !!filters.q || !!filters.type
  const today = campusToday()

  const toggleCategory = (c: Category) => {
    const current = filters.category ?? []
    update({ category: current.includes(c) ? current.filter((x) => x !== c) : [...current, c] })
  }

  return (
    <div className="mx-auto max-w-6xl px-4 py-8 sm:px-6 sm:py-10">
      <PageHeader
        title="Browse lost & found"
        description="Everything currently reported across campus. Private details are never shown here."
      />

      <div className="flex flex-col gap-3 sm:flex-row sm:items-center">
        <Tabs value={filters.type ?? 'ALL'} onValueChange={(v) => update({ type: v === 'ALL' ? undefined : (v as ReportType) })}>
          <TabsList className="h-11 w-full sm:w-auto">
            <TabsTrigger value="ALL" className="h-9 flex-1">All</TabsTrigger>
            <TabsTrigger value="LOST" className="h-9 flex-1">Lost</TabsTrigger>
            <TabsTrigger value="FOUND" className="h-9 flex-1">Found</TabsTrigger>
          </TabsList>
        </Tabs>
        <div className="flex flex-1 gap-2">
          <KeywordBox value={filters.q ?? ''} onChange={(q) => update({ q: q || undefined, sort: q ? filters.sort : filters.sort === 'RELEVANCE' ? undefined : filters.sort })} />
          <Button
            variant="outline"
            className="h-11 lg:hidden"
            onClick={() => setShowFilters((s) => !s)}
            aria-expanded={showFilters}
            aria-controls="filters"
          >
            <SlidersHorizontal />
            <span className="hidden sm:inline">Filters</span>
            {activeFilterCount > 0 && <span className="rounded-full bg-primary px-1.5 text-xs text-primary-foreground">{activeFilterCount}</span>}
          </Button>
        </div>
      </div>

      <div className="mt-6 grid gap-8 lg:grid-cols-[240px_1fr]">
        <aside id="filters" className={cn('space-y-6 lg:block', showFilters ? 'block' : 'hidden')} aria-label="Filters">
          <fieldset>
            <legend className="mb-2.5 text-sm font-medium">Category</legend>
            <div className="flex flex-wrap gap-1.5">
              {CATEGORIES.map((c) => {
                const active = filters.category?.includes(c) ?? false
                return (
                  <button
                    key={c}
                    type="button"
                    aria-pressed={active}
                    onClick={() => toggleCategory(c)}
                    className={cn(
                      'inline-flex items-center gap-1.5 rounded-full border px-3 py-1.5 text-[13px] transition-colors',
                      active ? 'border-primary bg-accent text-accent-foreground' : 'bg-card hover:bg-secondary',
                    )}
                  >
                    <CategoryIcon category={c} className="size-3.5" />
                    {CATEGORY_LABELS[c]}
                  </button>
                )
              })}
            </div>
          </fieldset>
          <div className="space-y-2">
            <Label htmlFor="f-location">Location</Label>
            <NativeSelect
              id="f-location"
              value={filters.location ?? ''}
              onChange={(e) => update({ location: e.target.value || undefined })}
            >
              <option value="">Anywhere on campus</option>
              {locations.data?.map((l) => (
                <option key={l.code} value={l.code}>{l.name}</option>
              ))}
            </NativeSelect>
          </div>
          <fieldset className="space-y-2">
            <legend className="text-sm font-medium">Date lost or found</legend>
            <div className="grid grid-cols-2 gap-2 lg:grid-cols-1">
              <div>
                <Label htmlFor="f-from" className="mb-1 block text-xs font-normal text-muted-foreground">From</Label>
                <Input id="f-from" type="date" max={filters.to ?? today} value={filters.from ?? ''} onChange={(e) => update({ from: e.target.value || undefined })} />
              </div>
              <div>
                <Label htmlFor="f-to" className="mb-1 block text-xs font-normal text-muted-foreground">To</Label>
                <Input id="f-to" type="date" min={filters.from} max={today} value={filters.to ?? ''} onChange={(e) => update({ to: e.target.value || undefined })} />
              </div>
            </div>
          </fieldset>
          <div className="space-y-2">
            <Label htmlFor="f-sort">Sort by</Label>
            <NativeSelect id="f-sort" value={filters.sort ?? 'NEWEST'} onChange={(e) => update({ sort: e.target.value as SearchSort })}>
              {(Object.keys(SORTS) as SearchSort[])
                .filter((s) => s !== 'RELEVANCE' || filters.q)
                .map((s) => (
                  <option key={s} value={s}>{SORTS[s]}</option>
                ))}
            </NativeSelect>
          </div>
          {hasAnyFilter && (
            <Button variant="ghost" size="sm" onClick={clear}><X />Clear all filters</Button>
          )}
        </aside>

        <section aria-live="polite" aria-busy={results.isFetching}>
          {results.isError ? (
            <ErrorState error={results.error} onRetry={() => results.refetch()} />
          ) : results.isPending ? (
            <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-3">
              {Array.from({ length: 6 }, (_, i) => <ItemCardSkeleton key={i} />)}
            </div>
          ) : results.data.totalElements === 0 ? (
            <EmptyState
              icon={PackageSearch}
              title="No items match"
              description={hasAnyFilter ? 'Try fewer filters or a different keyword.' : 'Nothing has been reported yet.'}
              action={
                <div className="flex flex-wrap justify-center gap-2">
                  {hasAnyFilter && <Button variant="outline" onClick={clear}>Clear filters</Button>}
                  <Button asChild><Link to="/report">Report an item</Link></Button>
                </div>
              }
            />
          ) : (
            <>
              <p className="mb-4 text-sm text-muted-foreground">
                {results.data.totalIsLowerBound
                  ? `${results.data.totalElements.toLocaleString('en-IN')}+ items`
                  : pluralize(results.data.totalElements, 'item')}
                {filters.q && <> for “{filters.q}”</>}
              </p>
              <div className={cn('grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-3 transition-opacity', results.isPlaceholderData && 'opacity-60')}>
                {results.data.content.map((r) => <ItemCard key={r.id} report={r} />)}
              </div>
              <Pagination
                page={results.data.page}
                totalPages={results.data.totalPages}
                onChange={(page) => update({ page }, false)}
              />
            </>
          )}
        </section>
      </div>
    </div>
  )
}
