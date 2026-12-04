import { Link, useNavigate, useSearchParams } from 'react-router'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  ArrowLeft, BellOff, CheckCheck, CheckCircle2, Gavel, Handshake, MessageSquare, MessagesSquare, Sparkles, Undo2, UserCheck, UserX, Inbox as InboxIcon,
} from 'lucide-react'
import { ClaimConversation } from '@/components/ClaimConversation'
import { ClaimStatusBadge } from '@/components/StatusBadge'
import { Avatar, EmptyState, ErrorState, PageHeader } from '@/components/States'
import { Button } from '@/components/ui/button'
import { Card } from '@/components/ui/card'
import { Skeleton } from '@/components/ui/skeleton'
import { Tabs, TabsList, TabsTrigger } from '@/components/ui/tabs'
import { api } from '@/lib/api'
import { timeAgo } from '@/lib/format'
import type { AppNotification, NotificationType } from '@/lib/types'
import { cn } from '@/lib/utils'

const ICONS: Record<NotificationType, typeof Sparkles> = {
  MATCH_FOUND: Sparkles,
  CLAIM_RECEIVED: InboxIcon,
  CLAIM_APPROVED: UserCheck,
  CLAIM_REJECTED: UserX,
  CLAIM_WITHDRAWN: Undo2,
  HANDOVER_CONFIRMED: Handshake,
  ITEM_RETURNED: CheckCircle2,
  NEW_MESSAGE: MessageSquare,
  MODERATION: Gavel,
}

function Notifications() {
  const queryClient = useQueryClient()
  const navigate = useNavigate()
  const list = useQuery({ queryKey: ['notifications', 'list'], queryFn: () => api.notifications.list(), refetchInterval: 30_000 })
  const invalidate = () => {
    queryClient.invalidateQueries({ queryKey: ['notifications'] })
    queryClient.invalidateQueries({ queryKey: ['dashboard'] })
  }
  const markAll = useMutation({ mutationFn: api.notifications.markAllRead, onSuccess: invalidate })
  const open = async (n: AppNotification) => {
    if (!n.read) {
      await api.notifications.markRead(n.id).catch(() => undefined)
      invalidate()
    }
    if (n.link) navigate(n.link)
  }

  if (list.isPending) return <div className="space-y-2">{[0, 1, 2, 3].map((i) => <Skeleton key={i} className="h-16 w-full rounded-xl" />)}</div>
  if (list.isError) return <ErrorState error={list.error} onRetry={() => list.refetch()} />
  const items = list.data.content
  if (items.length === 0) {
    return <EmptyState icon={BellOff} title="You're all caught up" description="We'll let you know about new matches, claims and messages." />
  }
  const unread = items.filter((n) => !n.read).length
  return (
    <div>
      <div className="mb-3 flex items-center justify-between">
        <p className="text-sm text-muted-foreground">{unread > 0 ? `${unread} unread` : 'All read'}</p>
        {unread > 0 && (
          <Button variant="ghost" size="sm" disabled={markAll.isPending} onClick={() => markAll.mutate()}>
            <CheckCheck />Mark all as read
          </Button>
        )}
      </div>
      <Card className="divide-y overflow-hidden">
        {items.map((n) => {
          const Icon = ICONS[n.type]
          return (
            <button
              key={n.id}
              type="button"
              onClick={() => open(n)}
              className={cn('flex w-full gap-3 p-4 text-left transition-colors hover:bg-secondary/60', !n.read && 'bg-accent/30')}
            >
              <span className={cn('flex size-9 shrink-0 items-center justify-center rounded-full', n.read ? 'bg-secondary text-muted-foreground' : 'bg-accent text-accent-foreground')}>
                <Icon className="size-4" />
              </span>
              <span className="min-w-0 flex-1">
                <span className="flex items-start justify-between gap-3">
                  <span className={cn('text-sm', !n.read && 'font-semibold')}>{n.title}</span>
                  <span className="shrink-0 text-xs text-muted-foreground">{timeAgo(n.createdAt)}</span>
                </span>
                <span className="mt-0.5 line-clamp-2 block text-[13px] text-muted-foreground">{n.body}</span>
              </span>
              {!n.read && <span className="mt-2 size-2 shrink-0 rounded-full bg-lost" aria-label="Unread" />}
            </button>
          )
        })}
      </Card>
    </div>
  )
}

function Conversations({ selected, onSelect }: { selected: number | null; onSelect: (id: number | null) => void }) {
  const list = useQuery({ queryKey: ['conversations'], queryFn: api.claims.conversations, refetchInterval: 30_000 })
  if (list.isPending) return <div className="space-y-2">{[0, 1, 2].map((i) => <Skeleton key={i} className="h-16 w-full rounded-xl" />)}</div>
  if (list.isError) return <ErrorState error={list.error} onRetry={() => list.refetch()} />
  const items = list.data.content
  if (items.length === 0) {
    return (
      <EmptyState
        icon={MessagesSquare}
        title="No conversations yet"
        description="A private conversation opens with every claim, so finders and owners can arrange a handover."
      />
    )
  }
  const current = items.find((c) => c.claimId === selected) ?? null
  return (
    <Card className="grid overflow-hidden md:h-[600px] md:grid-cols-[320px_1fr]">
      <ul className={cn('divide-y overflow-y-auto border-r', current && 'hidden md:block')}>
        {items.map((c) => (
          <li key={c.claimId}>
            <button
              type="button"
              onClick={() => onSelect(c.claimId)}
              aria-current={c.claimId === selected}
              className={cn('flex w-full gap-3 p-3.5 text-left hover:bg-secondary/60', c.claimId === selected && 'bg-secondary')}
            >
              <Avatar name={c.otherPartyName} className="size-9" />
              <span className="min-w-0 flex-1">
                <span className="flex items-center justify-between gap-2">
                  <span className="truncate text-sm font-medium">{c.otherPartyName}</span>
                  <span className="shrink-0 text-[11px] text-muted-foreground">{timeAgo(c.lastActivityAt)}</span>
                </span>
                <span className="block truncate text-xs text-muted-foreground">{c.itemTitle}</span>
                <span className="mt-0.5 block truncate text-[13px]">{c.lastMessage ?? 'No messages yet'}</span>
              </span>
            </button>
          </li>
        ))}
      </ul>
      {current ? (
        <div className="flex min-h-[480px] flex-col md:min-h-0">
          <div className="flex items-center gap-3 border-b p-3">
            <Button variant="ghost" size="icon-sm" className="md:hidden" onClick={() => onSelect(null)} aria-label="Back to conversations">
              <ArrowLeft />
            </Button>
            <div className="min-w-0 flex-1">
              <p className="truncate text-sm font-medium">{current.otherPartyName}</p>
              <Link to={`/claims/${current.claimId}`} className="block truncate text-xs text-primary hover:underline">
                {current.viewerRole === 'FINDER' ? 'Their claim' : 'Your claim'} · {current.itemTitle}
              </Link>
            </div>
            <ClaimStatusBadge status={current.status} handoverComplete={current.handoverComplete} />
          </div>
          <ClaimConversation
            key={current.claimId}
            claimId={current.claimId}
            canMessage={current.status === 'PENDING' || (current.status === 'APPROVED' && !current.handoverComplete)}
            className="min-h-0 flex-1"
          />
        </div>
      ) : (
        <div className="hidden items-center justify-center text-sm text-muted-foreground md:flex">Select a conversation</div>
      )}
    </Card>
  )
}

export default function InboxPage() {
  const [params, setParams] = useSearchParams()
  const tab = params.get('tab') === 'messages' ? 'messages' : 'notifications'
  const claim = params.get('claim') ? Number(params.get('claim')) : null
  return (
    <div className="mx-auto max-w-5xl px-4 py-8 sm:px-6 sm:py-10">
      <PageHeader title="Inbox" description="Updates about your reports and private conversations about claims." />
      <Tabs value={tab} onValueChange={(v) => setParams(v === 'messages' ? { tab: 'messages' } : {})} className="mb-5">
        <TabsList>
          <TabsTrigger value="notifications">Notifications</TabsTrigger>
          <TabsTrigger value="messages">Conversations</TabsTrigger>
        </TabsList>
      </Tabs>
      {tab === 'notifications' ? (
        <Notifications />
      ) : (
        <Conversations
          selected={claim}
          onSelect={(id) => setParams(id ? { tab: 'messages', claim: String(id) } : { tab: 'messages' })}
        />
      )}
    </div>
  )
}
