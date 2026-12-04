import { Link, useParams } from 'react-router'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { toast } from 'sonner'
import { ArrowLeft, Check, CheckCircle2, Handshake, Lock, MapPin, ShieldAlert, ShieldCheck, XCircle } from 'lucide-react'
import { ActionDialog } from '@/components/ActionDialog'
import { ClaimConversation } from '@/components/ClaimConversation'
import { ItemRow } from '@/components/ItemCard'
import { ClaimStatusBadge } from '@/components/StatusBadge'
import { ErrorState } from '@/components/States'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card'
import { Skeleton } from '@/components/ui/skeleton'
import { api } from '@/lib/api'
import { formatDateTime } from '@/lib/format'
import type { ClaimDetail } from '@/lib/types'
import { cn } from '@/lib/utils'

type StepState = 'done' | 'current' | 'upcoming' | 'stopped'

function steps(c: ClaimDetail): { label: string; state: StepState; detail?: string }[] {
  const decided = c.status !== 'PENDING'
  const approved = c.status === 'APPROVED'
  const returned = !!c.handover.completedAt
  const stopped = c.status === 'REJECTED' || c.status === 'WITHDRAWN'
  return [
    { label: 'Claim submitted', state: 'done', detail: formatDateTime(c.createdAt) },
    {
      label: stopped ? (c.status === 'REJECTED' ? 'Not approved' : 'Withdrawn') : 'Finder reviews answer',
      state: stopped ? 'stopped' : decided ? 'done' : 'current',
      detail: c.decidedAt ? formatDateTime(c.decidedAt) : undefined,
    },
    {
      label: 'Handover at a collection point',
      state: stopped ? 'upcoming' : returned ? 'done' : approved ? 'current' : 'upcoming',
      detail: approved && !returned
        ? `${c.handover.finderConfirmed ? 'Finder confirmed' : 'Finder pending'} · ${c.handover.claimantConfirmed ? 'owner confirmed' : 'owner pending'}`
        : undefined,
    },
    { label: 'Returned', state: returned ? 'done' : 'upcoming', detail: c.handover.completedAt ? formatDateTime(c.handover.completedAt) : undefined },
  ]
}

function Progress({ claim }: { claim: ClaimDetail }) {
  return (
    <ol className="space-y-0">
      {steps(claim).map((s, i, all) => (
        <li key={s.label} className="relative flex gap-3 pb-5 last:pb-0">
          {i < all.length - 1 && <span className={cn('absolute top-7 left-[13px] h-[calc(100%-24px)] w-px', s.state === 'done' ? 'bg-primary' : 'bg-border')} />}
          <span
            className={cn(
              'z-10 flex size-7 shrink-0 items-center justify-center rounded-full border-2 text-xs',
              s.state === 'done' && 'border-primary bg-primary text-primary-foreground',
              s.state === 'current' && 'border-primary bg-card text-primary',
              s.state === 'upcoming' && 'bg-card text-muted-foreground',
              s.state === 'stopped' && 'border-destructive bg-destructive text-white',
            )}
          >
            {s.state === 'done' ? <Check className="size-3.5" /> : s.state === 'stopped' ? <XCircle className="size-3.5" /> : i + 1}
          </span>
          <div className="pt-0.5">
            <p className={cn('text-sm font-medium', s.state === 'upcoming' && 'text-muted-foreground')}>{s.label}</p>
            {s.detail && <p className="text-xs text-muted-foreground">{s.detail}</p>}
          </div>
        </li>
      ))}
    </ol>
  )
}

function Actions({ claim, onUpdate }: { claim: ClaimDetail; onUpdate: (c: ClaimDetail) => void }) {
  const a = claim.actions
  const isFinder = claim.viewerRole === 'FINDER'
  const myConfirmation = isFinder ? claim.handover.finderConfirmed : claim.handover.claimantConfirmed
  // After confirming, the server offers no more actions; the panel must still say what happens next.
  const waitingForOther = claim.status === 'APPROVED' && myConfirmation && !claim.handover.completedAt
  if (!a.canApprove && !a.canReject && !a.canWithdraw && !a.canConfirmHandover && !waitingForOther) return null
  return (
    <Card className="border-primary/25">
      <CardContent className="space-y-3 pt-5">
        {a.canApprove && (
          <p className="text-sm">
            Compare the answer with what you know about the item. If you’re unsure, ask a follow-up question in the conversation first.
          </p>
        )}
        {(a.canConfirmHandover || waitingForOther) && (
          <p className="text-sm">
            {myConfirmation
              ? 'You confirmed the handover. Waiting for the other person to confirm.'
              : `Confirm once the item has physically changed hands. It is marked returned only when both of you confirm.`}
          </p>
        )}
        <div className="flex flex-wrap gap-2">
          {a.canApprove && (
            <ActionDialog
              trigger={<Button><ShieldCheck />Approve claim</Button>}
              title="Approve this claim?"
              description={`${claim.claimantName} will be told to arrange a handover with you. Other claims stay open until the item is returned.`}
              confirmLabel="Approve"
              note={{ label: 'Message to the claimant', placeholder: 'e.g. Your answer matches — let’s meet at the library desk.' }}
              onConfirm={async (note) => {
                onUpdate(await api.claims.approve(claim.id, note || undefined))
                toast.success('Claim approved')
              }}
            />
          )}
          {a.canReject && (
            <ActionDialog
              trigger={<Button variant="outline"><XCircle />Decline</Button>}
              title="Decline this claim?"
              description="The claimant will be notified. Keep the note factual — don't reveal the correct answer."
              confirmLabel="Decline claim"
              confirmVariant="destructive"
              note={{ label: 'Reason', placeholder: 'e.g. The answer doesn’t match the item.' }}
              onConfirm={async (note) => {
                onUpdate(await api.claims.reject(claim.id, note || undefined))
                toast.success('Claim declined')
              }}
            />
          )}
          {a.canConfirmHandover && !myConfirmation && (
            <ActionDialog
              trigger={<Button><Handshake />Confirm handover</Button>}
              title={isFinder ? 'Did you hand the item over?' : 'Did you receive your item?'}
              description="Only confirm after the item has actually changed hands. This can't be undone."
              confirmLabel="Yes, confirm"
              onConfirm={async () => {
                const updated = await api.claims.confirmHandover(claim.id)
                onUpdate(updated)
                toast.success(updated.handover.completedAt ? 'Item returned — thank you!' : 'Handover confirmed')
              }}
            />
          )}
          {a.canWithdraw && (
            <ActionDialog
              trigger={<Button variant="ghost" className="text-muted-foreground">Withdraw claim</Button>}
              title="Withdraw your claim?"
              description="Use this if the item isn’t yours after all. The finder will be notified."
              confirmLabel="Withdraw"
              confirmVariant="destructive"
              onConfirm={async () => {
                onUpdate(await api.claims.withdraw(claim.id))
                toast.success('Claim withdrawn')
              }}
            />
          )}
        </div>
      </CardContent>
    </Card>
  )
}

export default function ClaimPage() {
  const { id } = useParams()
  const claimId = Number(id)
  const queryClient = useQueryClient()
  const claim = useQuery({ queryKey: ['claim', claimId], queryFn: () => api.claims.get(claimId), refetchInterval: 30_000 })

  if (claim.isPending) {
    return <div className="mx-auto max-w-5xl space-y-4 px-4 py-10"><Skeleton className="h-8 w-64" /><Skeleton className="h-80 w-full" /></div>
  }
  if (claim.isError) return <div className="mx-auto max-w-lg px-4 py-16"><ErrorState error={claim.error} onRetry={() => claim.refetch()} /></div>

  const c = claim.data
  const onUpdate = (updated: ClaimDetail) => {
    queryClient.setQueryData(['claim', claimId], updated)
    queryClient.invalidateQueries({ queryKey: ['claims'] })
    queryClient.invalidateQueries({ queryKey: ['report', c.item.id] })
    queryClient.invalidateQueries({ queryKey: ['dashboard'] })
    queryClient.invalidateQueries({ queryKey: ['messages', claimId] })
  }
  const isFinder = c.viewerRole === 'FINDER'
  const otherName = isFinder ? c.claimantName : c.finderName
  const returned = !!c.handover.completedAt

  return (
    <div className="mx-auto max-w-5xl px-4 py-8 sm:px-6 sm:py-10">
      <Button variant="ghost" size="sm" asChild className="-ml-2 mb-4 text-muted-foreground">
        <Link to={isFinder ? `/items/${c.item.id}` : '/dashboard'}><ArrowLeft />{isFinder ? 'Back to item' : 'Dashboard'}</Link>
      </Button>
      <div className="mb-6 flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-2xl font-semibold sm:text-3xl">
            {c.viewerRole === 'MODERATOR' ? `Claim #${c.id}` : isFinder ? `Claim from ${c.claimantName}` : 'Your claim'}
          </h1>
          <p className="mt-1 text-muted-foreground">
            {c.viewerRole === 'MODERATOR' ? `${c.claimantName} → item found by ${c.finderName}` : `With ${otherName}`}
          </p>
        </div>
        <ClaimStatusBadge status={c.status} handoverComplete={returned} />
      </div>

      {returned && (
        <div className="mb-6 flex items-center gap-3 rounded-xl border border-returned/30 bg-returned-soft p-4 text-returned-ink">
          <CheckCircle2 className="size-5 shrink-0" />
          <p className="text-sm font-medium">Returned on {formatDateTime(c.handover.completedAt!)}. Both sides confirmed the handover.</p>
        </div>
      )}
      {c.viewerRole === 'MODERATOR' && (
        <div className="mb-6 flex items-center gap-3 rounded-xl border bg-card p-4 text-sm">
          <ShieldAlert className="size-5 shrink-0 text-warning" />
          Moderator view. Revoke disputed approvals from the moderation dashboard.
        </div>
      )}

      <div className="grid gap-6 lg:grid-cols-[1fr_380px]">
        <div className="space-y-6">
          <Card>
            <CardContent className="pt-5">
              <Link to={`/items/${c.item.id}`} className="block rounded-lg hover:bg-secondary/60"><ItemRow report={c.item} /></Link>
            </CardContent>
          </Card>

          <Card>
            <CardHeader className="pb-3">
              <CardTitle className="flex items-center gap-2"><Lock className="size-4 text-muted-foreground" />Ownership verification</CardTitle>
            </CardHeader>
            <CardContent className="space-y-4">
              <div>
                <p className="text-xs text-muted-foreground">Finder’s question</p>
                <p className="font-medium">{c.verificationQuestion}</p>
              </div>
              <div className="rounded-lg bg-secondary/70 p-3.5">
                <p className="text-xs text-muted-foreground">{isFinder ? `${c.claimantName}’s answer` : 'Your answer'}</p>
                <p className="mt-0.5 whitespace-pre-line">{c.verificationAnswer}</p>
              </div>
              {c.supportingDetails && (
                <div>
                  <p className="text-xs text-muted-foreground">Supporting details</p>
                  <p className="whitespace-pre-line text-[15px]">{c.supportingDetails}</p>
                </div>
              )}
              {c.lostReport && (
                <div>
                  <p className="mb-1.5 text-xs text-muted-foreground">Linked lost report</p>
                  <Link to={`/items/${c.lostReport.id}`} className="block rounded-lg border p-2.5 hover:bg-secondary/60"><ItemRow report={c.lostReport} /></Link>
                </div>
              )}
              {c.decisionNote && (
                <div className="border-t pt-4">
                  <p className="text-xs text-muted-foreground">Finder’s note</p>
                  <p className="text-[15px]">{c.decisionNote}</p>
                </div>
              )}
            </CardContent>
          </Card>

          <Actions claim={c} onUpdate={onUpdate} />

          {c.status === 'APPROVED' && !returned && c.collectionPoints.length > 0 && (
            <Card>
              <CardHeader className="pb-3">
                <CardTitle>Suggested collection points</CardTitle>
              </CardHeader>
              <CardContent>
                <ul className="grid gap-2 sm:grid-cols-3">
                  {c.collectionPoints.map((p) => (
                    <li key={p.code} className="flex items-center gap-2 rounded-lg border p-3 text-sm">
                      <MapPin className="size-4 shrink-0 text-primary" />{p.name}
                    </li>
                  ))}
                </ul>
                <p className="mt-3 text-xs text-muted-foreground">Staffed, public places. Meet during the day and check the item before confirming.</p>
              </CardContent>
            </Card>
          )}
        </div>

        <div className="space-y-6">
          <Card>
            <CardHeader className="pb-3"><CardTitle>Progress</CardTitle></CardHeader>
            <CardContent><Progress claim={c} /></CardContent>
          </Card>
          <Card className="overflow-hidden">
            <CardHeader className="border-b pb-3"><CardTitle>Conversation</CardTitle></CardHeader>
            <ClaimConversation claimId={c.id} canMessage={c.actions.canMessage} className="h-[420px]" />
          </Card>
        </div>
      </div>
    </div>
  )
}
