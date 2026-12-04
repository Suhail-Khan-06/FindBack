import { useState } from 'react'
import { Link, useNavigate } from 'react-router'
import { useQuery } from '@tanstack/react-query'
import {
  ArrowRight, BadgeCheck, EyeOff, Handshake, ListChecks, Lock, MessageSquare, Search, SearchX, Sparkles,
} from 'lucide-react'
import { ItemCard, ItemCardSkeleton } from '@/components/ItemCard'
import { CategoryIcon } from '@/components/CategoryIcon'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { api } from '@/lib/api'
import { useAuth } from '@/lib/auth-context'

function HeroSearch() {
  const [q, setQ] = useState('')
  const navigate = useNavigate()
  return (
    <form
      role="search"
      className="flex w-full max-w-xl gap-2 rounded-2xl border bg-card p-2 shadow-sm"
      onSubmit={(e) => {
        e.preventDefault()
        navigate(q.trim() ? `/browse?q=${encodeURIComponent(q.trim())}` : '/browse')
      }}
    >
      <label htmlFor="hero-search" className="sr-only">Search lost and found items</label>
      <div className="relative flex-1">
        <Search className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-muted-foreground" />
        <Input
          id="hero-search"
          value={q}
          onChange={(e) => setQ(e.target.value)}
          placeholder="Try “blue backpack” or “earbuds”"
          className="h-11 border-0 pl-9 shadow-none focus-visible:outline-0"
        />
      </div>
      <Button type="submit" size="lg" className="h-11">Search</Button>
    </form>
  )
}

/** A static illustration of how a suggestion is explained. Clearly an example, not live data. */
function MatchPreview() {
  const rows: [string, number][] = [
    ['Description', 0.82],
    ['Location', 1],
    ['Time', 1],
    ['Colour & brand', 1],
  ]
  return (
    <div className="relative mx-auto w-full max-w-sm" aria-hidden="true">
      <div className="absolute -inset-6 -z-10 rounded-[2rem] bg-[radial-gradient(ellipse_at_top,var(--accent),transparent_70%)]" />
      <div className="rotate-[-2deg] rounded-2xl border bg-card p-4 shadow-sm">
        <div className="flex items-center gap-3">
          <div className="flex size-11 items-center justify-center rounded-xl bg-lost-soft text-lost"><CategoryIcon category="BAGS" className="size-5" /></div>
          <div>
            <p className="text-xs font-medium text-lost-ink">You lost</p>
            <p className="text-sm font-semibold">Blue Wildcraft backpack</p>
          </div>
        </div>
      </div>
      <div className="relative z-10 -mt-2 ml-6 rotate-[1.5deg] rounded-2xl border bg-card p-5 shadow-lg">
        <div className="flex items-center justify-between">
          <div className="flex items-center gap-3">
            <div className="flex size-11 items-center justify-center rounded-xl bg-found-soft text-found"><CategoryIcon category="BAGS" className="size-5" /></div>
            <div>
              <p className="text-xs font-medium text-found-ink">Someone found</p>
              <p className="text-sm font-semibold">Blue backpack, canteen</p>
            </div>
          </div>
          <span className="shrink-0 rounded-full bg-found-soft px-2.5 py-1 text-xs font-semibold whitespace-nowrap text-found-ink">Strong match</span>
        </div>
        <div className="mt-4 space-y-2.5">
          {rows.map(([label, value]) => (
            <div key={label} className="grid grid-cols-[96px_1fr] items-center gap-3 text-xs">
              <span className="text-muted-foreground">{label}</span>
              <span className="h-1.5 overflow-hidden rounded-full bg-secondary">
                <span className="block h-full rounded-full bg-primary" style={{ width: `${value * 100}%` }} />
              </span>
            </div>
          ))}
        </div>
        <p className="mt-4 border-t pt-3 text-xs text-muted-foreground">
          Same brand and colour · found within an hour, same place
        </p>
      </div>
      <p className="mt-4 text-center text-xs text-muted-foreground">Example of an explained suggestion</p>
    </div>
  )
}

function LiveStats() {
  const stats = useQuery({ queryKey: ['meta', 'stats'], queryFn: api.meta.stats })
  const items: [string, number | undefined][] = [
    ['items reported lost', stats.data?.activeLost],
    ['found items waiting', stats.data?.activeFound],
    ['returned to owners', stats.data?.recoveries],
  ]
  return (
    <dl className="mt-10 grid max-w-lg grid-cols-3 gap-6">
      {items.map(([label, value]) => (
        <div key={label} className="flex flex-col">
          <dt className="text-[13px] leading-snug text-muted-foreground">{label}</dt>
          <dd className="order-first font-display text-2xl font-semibold tabular-nums sm:text-3xl">
            {value ?? <span className="inline-block h-7 w-10 animate-pulse rounded bg-secondary align-middle" />}
          </dd>
        </div>
      ))}
    </dl>
  )
}

const STEPS = [
  {
    icon: ListChecks,
    title: 'Report in a minute',
    body: 'Describe what you lost or found, where and roughly when. Add a photo if you have one.',
  },
  {
    icon: Sparkles,
    title: 'See explained matches',
    body: 'FindBack ranks likely matches by description, place, time and details — and tells you why.',
  },
  {
    icon: BadgeCheck,
    title: 'Prove it’s yours',
    body: 'Finders ask a private question only the owner can answer. Nothing is approved automatically.',
  },
  {
    icon: Handshake,
    title: 'Hand it over safely',
    body: 'Agree on a campus collection point in a private chat. Both sides confirm the return.',
  },
]

const PRIVACY = [
  { icon: EyeOff, text: 'Public listings never show phone numbers, emails, ID numbers or exact addresses.' },
  { icon: Lock, text: 'Verification answers and private notes are visible only to the finder and the claimant.' },
  { icon: MessageSquare, text: 'Coordination happens in a private conversation — no need to share your contact details.' },
]

export function LandingPage() {
  const { user } = useAuth()
  const recent = useQuery({
    queryKey: ['reports', 'landing-recent'],
    queryFn: () => api.reports.search({ type: 'FOUND', sort: 'NEWEST', size: 4 }),
  })

  return (
    <>
      <section className="relative overflow-hidden border-b">
        <div className="absolute inset-0 -z-10 bg-[radial-gradient(60rem_30rem_at_85%_-10%,var(--accent),transparent)]" />
        <div className="mx-auto grid max-w-6xl items-center gap-12 px-4 py-14 sm:px-6 md:py-20 lg:grid-cols-[1.15fr_1fr]">
          <div>
            <p className="mb-4 inline-flex items-center gap-2 rounded-full border bg-card px-3 py-1 text-[13px] text-muted-foreground">
              <span className="size-1.5 rounded-full bg-success" />
              Campus lost &amp; found, rebuilt
            </p>
            <h1 className="text-[2.6rem] leading-[1.05] font-semibold text-balance sm:text-6xl">
              Lost it on campus? <span className="text-primary">Let’s get it back.</span>
            </h1>
            <p className="mt-5 max-w-lg text-lg text-pretty text-muted-foreground">
              FindBack connects people who lost something with people who found it — with matches you can understand
              and a verification step that keeps items out of the wrong hands.
            </p>
            <div className="mt-8 flex flex-col gap-3 sm:flex-row">
              <Button size="lg" asChild className="bg-lost hover:bg-lost/90">
                <Link to={user ? '/report/lost' : '/register?intent=lost'}><SearchX />I lost something</Link>
              </Button>
              <Button size="lg" asChild>
                <Link to={user ? '/report/found' : '/register?intent=found'}><Sparkles />I found something</Link>
              </Button>
            </div>
            <LiveStats />
          </div>
          <MatchPreview />
        </div>
      </section>

      <section className="mx-auto max-w-6xl px-4 py-14 sm:px-6">
        <div className="flex flex-col items-center gap-6 text-center">
          <h2 className="text-2xl font-semibold sm:text-3xl">Looking for something?</h2>
          <HeroSearch />
        </div>
        <div className="mt-12 flex items-end justify-between">
          <div>
            <h2 className="text-xl font-semibold">Recently found</h2>
            <p className="text-sm text-muted-foreground">Handed in by people across campus</p>
          </div>
          <Button variant="ghost" asChild><Link to="/browse?type=FOUND">See all<ArrowRight /></Link></Button>
        </div>
        <div className="mt-5 grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
          {recent.isPending
            ? Array.from({ length: 4 }, (_, i) => <ItemCardSkeleton key={i} />)
            : recent.data?.content.map((r) => <ItemCard key={r.id} report={r} />)}
        </div>
        {recent.data && recent.data.content.length === 0 && (
          <p className="mt-4 rounded-xl border border-dashed p-8 text-center text-sm text-muted-foreground">
            Nothing has been handed in yet. Found something? Be the first to report it.
          </p>
        )}
      </section>

      <section className="border-y bg-card">
        <div className="mx-auto max-w-6xl px-4 py-16 sm:px-6">
          <h2 className="max-w-xl text-2xl font-semibold sm:text-3xl">From “has anyone seen…?” to back in your bag</h2>
          <ol className="mt-10 grid gap-8 sm:grid-cols-2 lg:grid-cols-4">
            {STEPS.map((step, i) => (
              <li key={step.title}>
                <div className="flex items-center gap-3">
                  <span className="flex size-10 items-center justify-center rounded-xl bg-accent text-accent-foreground">
                    <step.icon className="size-5" />
                  </span>
                  <span className="font-display text-sm font-semibold text-muted-foreground">0{i + 1}</span>
                </div>
                <h3 className="mt-4 font-sans text-base font-semibold">{step.title}</h3>
                <p className="mt-1.5 text-sm leading-relaxed text-muted-foreground">{step.body}</p>
              </li>
            ))}
          </ol>
        </div>
      </section>

      <section className="mx-auto grid max-w-6xl gap-10 px-4 py-16 sm:px-6 lg:grid-cols-2">
        <div>
          <h2 className="text-2xl font-semibold sm:text-3xl">Private by design</h2>
          <p className="mt-3 max-w-md text-muted-foreground">
            A lost-and-found board is only useful if it can’t be used to collect other people’s belongings — or their
            personal data.
          </p>
        </div>
        <ul className="space-y-4">
          {PRIVACY.map((p) => (
            <li key={p.text} className="flex gap-4 rounded-xl border bg-card p-4">
              <p.icon className="mt-0.5 size-5 shrink-0 text-primary" />
              <span className="text-[15px]">{p.text}</span>
            </li>
          ))}
        </ul>
      </section>
    </>
  )
}
