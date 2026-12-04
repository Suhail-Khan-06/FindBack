import { useState } from 'react'
import { Link, Navigate, useNavigate } from 'react-router'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { ArrowRight, Loader2 } from 'lucide-react'
import { toast } from 'sonner'
import { PageHeader } from '@/components/States'
import { Button } from '@/components/ui/button'
import { Card, CardContent } from '@/components/ui/card'
import { api, errorMessage } from '@/lib/api'
import { useAuth } from '@/lib/auth-context'

const DEMO_PASSWORD = 'findback-demo'

interface Step {
  title: string
  what: string
  watch: string
  as?: string
  /** Resolves the page to open once signed in as {@link as}. */
  target: () => Promise<string>
}

async function myReport(title: string, suffix = ''): Promise<string> {
  const page = await api.reports.mine('all')
  const report = page.content.find((r) => r.title === title)
  return report ? `/items/${report.id}${suffix}` : '/dashboard'
}

async function myClaim(itemTitle: string): Promise<string> {
  const page = await api.claims.mine()
  const claim = page.content.find((c) => c.item.title === itemTitle)
  return claim ? `/claims/${claim.id}` : '/dashboard'
}

const STEPS: Step[] = [
  {
    title: 'Browse as a visitor',
    what: 'Search the public listings without an account.',
    watch: 'Only public details are shown: no contacts, no verification questions or answers.',
    target: async () => '/browse?q=wildcraft',
  },
  {
    title: 'See explained matches',
    what: 'Asha lost a black wallet at the library. Open her suggested matches.',
    watch: 'Each suggestion lists what agrees, what conflicts and what is unknown. The score ranks; it is not a probability.',
    as: 'asha@findback.demo',
    target: () => myReport('Black leather wallet', '/matches'),
  },
  {
    title: 'Review competing claims',
    what: 'Neha found an earbuds case. Two people claimed it; one answer was wrong.',
    watch: 'The finder compares private answers and approves explicitly. Nothing is approved automatically.',
    as: 'neha@findback.demo',
    target: () => myReport('White earbuds case'),
  },
  {
    title: 'A handover in progress',
    what: 'Ravi’s ID card claim is approved, and the finder has confirmed the handover.',
    watch: 'The item is returned only when both people confirm. Ravi has not yet.',
    as: 'ravi@findback.demo',
    target: () => myClaim('Student ID card'),
  },
  {
    title: 'A completed recovery',
    what: 'Fatima got her hostel keys back.',
    watch: 'Recovery history with the timeline and time to return.',
    as: 'fatima@findback.demo',
    target: async () => '/history',
  },
  {
    title: 'Moderation',
    what: 'The campus moderator’s view.',
    watch: 'Weekly reports vs recoveries, flagged listings, users, claims and the audit log.',
    as: 'admin@findback.demo',
    target: async () => '/admin',
  },
]

export default function DemoTourPage() {
  const { user, login, logout } = useAuth()
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const [busy, setBusy] = useState<number | null>(null)
  const config = useQuery({ queryKey: ['meta', 'config'], queryFn: api.meta.config, staleTime: Infinity })

  if (config.data && !config.data.demoAccounts) return <Navigate to="/" replace />

  async function open(index: number, step: Step) {
    setBusy(index)
    try {
      if (step.as && user?.email !== step.as) {
        if (user) await logout()
        await login(step.as, DEMO_PASSWORD)
        queryClient.removeQueries({ predicate: (q) => q.queryKey[0] !== 'meta' })
      }
      navigate(await step.target())
    } catch (e) {
      toast.error(errorMessage(e))
    } finally {
      setBusy(null)
    }
  }

  return (
    <div className="mx-auto max-w-3xl px-4 py-10 sm:px-6">
      <PageHeader
        eyebrow="Demo"
        title="Guided tour"
        description="Six stops through the fictional demo data. Each button signs you in as the right person and opens the right page."
      />
      <ol className="mt-8 space-y-3">
        {STEPS.map((step, i) => (
          <li key={step.title}>
            <Card>
              <CardContent className="flex flex-col gap-4 pt-5 sm:flex-row sm:items-center">
                <span className="flex size-9 shrink-0 items-center justify-center rounded-full bg-primary/10 font-semibold text-primary">
                  {i + 1}
                </span>
                <div className="min-w-0 flex-1">
                  <h2 className="font-semibold">{step.title}</h2>
                  <p className="mt-0.5 text-sm">{step.what}</p>
                  <p className="mt-1 text-sm text-muted-foreground">{step.watch}</p>
                </div>
                <Button onClick={() => open(i, step)} disabled={busy !== null} className="shrink-0">
                  {busy === i ? <Loader2 className="animate-spin" /> : <ArrowRight />}
                  {step.as ? `Open as ${step.as.split('@')[0]![0]!.toUpperCase()}${step.as.split('@')[0]!.slice(1)}` : 'Open'}
                </Button>
              </CardContent>
            </Card>
          </li>
        ))}
      </ol>
      <p className="mt-6 text-sm text-muted-foreground">
        All people and items are fictional. Prefer to explore on your own? <Link className="font-medium text-primary hover:underline" to="/login">Pick a demo account</Link>.
      </p>
    </div>
  )
}
