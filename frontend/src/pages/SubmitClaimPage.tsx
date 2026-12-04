import { useState } from 'react'
import { Link, useNavigate, useParams, useSearchParams } from 'react-router'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { toast } from 'sonner'
import { ArrowLeft, Loader2, ShieldCheck } from 'lucide-react'
import { Field } from '@/components/FormField'
import { ItemRow } from '@/components/ItemCard'
import { ErrorState } from '@/components/States'
import { Button } from '@/components/ui/button'
import { Card, CardContent } from '@/components/ui/card'
import { NativeSelect, Textarea } from '@/components/ui/input'
import { Skeleton } from '@/components/ui/skeleton'
import { api, errorMessage } from '@/lib/api'

const schema = z.object({
  verificationAnswer: z.string().trim().min(2, 'Answer the finder’s question').max(500, 'Keep your answer under 500 characters'),
  supportingDetails: z.string().trim().max(1000, 'Keep this under 1000 characters'),
  lostReportId: z.string(),
})

export default function SubmitClaimPage() {
  const { id } = useParams()
  const reportId = Number(id)
  const [params] = useSearchParams()
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const [error, setError] = useState<string | null>(null)
  const report = useQuery({ queryKey: ['report', reportId], queryFn: () => api.reports.get(reportId) })
  const myLost = useQuery({
    queryKey: ['reports', 'mine', 'active'],
    queryFn: () => api.reports.mine('active'),
    select: (page) => page.content.filter((r) => r.type === 'LOST'),
  })
  const form = useForm<z.infer<typeof schema>>({
    resolver: zodResolver(schema),
    defaultValues: { verificationAnswer: '', supportingDetails: '', lostReportId: params.get('lost') ?? '' },
  })

  if (report.isPending) return <div className="mx-auto max-w-2xl space-y-4 px-4 py-10"><Skeleton className="h-8 w-60" /><Skeleton className="h-64 w-full" /></div>
  if (report.isError) return <div className="mx-auto max-w-lg px-4 py-16"><ErrorState error={report.error} /></div>
  const r = report.data
  if (r.type !== 'FOUND' || r.viewerIsOwner || r.status !== 'ACTIVE') {
    return (
      <div className="mx-auto max-w-lg px-4 py-16">
        <ErrorState error={new Error(r.viewerIsOwner ? 'You cannot claim an item you reported.' : 'This item is not accepting claims right now.')} />
      </div>
    )
  }

  const onSubmit = form.handleSubmit(async (v) => {
    setError(null)
    try {
      const claim = await api.claims.submit(
        r.id,
        v.verificationAnswer.trim(),
        v.supportingDetails.trim() || null,
        v.lostReportId ? Number(v.lostReportId) : null,
      )
      queryClient.invalidateQueries({ queryKey: ['claims'] })
      queryClient.invalidateQueries({ queryKey: ['dashboard'] })
      toast.success('Claim sent to the finder')
      navigate(`/claims/${claim.id}`, { replace: true })
    } catch (e) {
      setError(errorMessage(e))
    }
  })

  return (
    <div className="mx-auto max-w-2xl px-4 py-8 sm:px-6 sm:py-10">
      <Button variant="ghost" size="sm" asChild className="-ml-2 mb-4 text-muted-foreground">
        <Link to={`/items/${r.id}`}><ArrowLeft />Back to item</Link>
      </Button>
      <h1 className="text-2xl font-semibold sm:text-3xl">Claim this item</h1>
      <p className="mt-1.5 text-muted-foreground">{r.reporterName} will review your answer. Nothing is approved automatically.</p>

      <Card className="mt-6">
        <CardContent className="pt-5">
          <ItemRow report={{ ...r, descriptionPreview: r.description }} />
        </CardContent>
      </Card>

      <form onSubmit={onSubmit} noValidate className="mt-6 flex flex-col gap-5">
        {error && <div role="alert" className="rounded-xl border border-destructive/30 bg-[oklch(0.97_0.02_27)] px-4 py-3 text-sm text-destructive">{error}</div>}
        <div className="rounded-xl border border-primary/25 bg-accent/50 p-4">
          <p className="flex items-center gap-2 text-sm font-medium text-accent-foreground"><ShieldCheck className="size-4" />The finder asks</p>
          <p className="mt-1.5 text-lg font-medium">{r.verificationQuestion}</p>
        </div>
        <Field label="Your answer" hint="Only the finder will see this." error={form.formState.errors.verificationAnswer?.message}>
          <Textarea rows={3} maxLength={500} {...form.register('verificationAnswer')} />
        </Field>
        <Field
          label="Anything else that proves it's yours"
          optional
          hint="e.g. when you bought it, what's on the lock screen, a receipt you can show at handover."
          error={form.formState.errors.supportingDetails?.message}
        >
          <Textarea rows={3} maxLength={1000} {...form.register('supportingDetails')} />
        </Field>
        {myLost.data && myLost.data.length > 0 && (
          <Field label="Link your lost report" optional hint="Linked reports are marked returned together when the handover completes.">
            <NativeSelect {...form.register('lostReportId')}>
              <option value="">Don't link a report</option>
              {myLost.data.map((l) => <option key={l.id} value={l.id}>{l.title}</option>)}
            </NativeSelect>
          </Field>
        )}
        <div className="flex justify-end gap-2">
          <Button type="button" variant="outline" onClick={() => navigate(-1)}>Cancel</Button>
          <Button type="submit" size="lg" disabled={form.formState.isSubmitting}>
            {form.formState.isSubmitting && <Loader2 className="animate-spin" />}Send claim
          </Button>
        </div>
      </form>
    </div>
  )
}
