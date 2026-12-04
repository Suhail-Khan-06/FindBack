import { useEffect, useRef, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Loader2, MessagesSquare, Send } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { Textarea } from '@/components/ui/input'
import { api, errorMessage } from '@/lib/api'
import { formatDateTime, formatTime } from '@/lib/format'
import type { Message } from '@/lib/types'
import { cn } from '@/lib/utils'

/** Private thread between claimant and finder. Polled every 10 s while open (no websockets needed). */
export function ClaimConversation({ claimId, canMessage, className }: { claimId: number; canMessage: boolean; className?: string }) {
  const queryClient = useQueryClient()
  const [draft, setDraft] = useState('')
  const [error, setError] = useState<string | null>(null)
  const endRef = useRef<HTMLDivElement>(null)
  const messages = useQuery({
    queryKey: ['messages', claimId],
    queryFn: () => api.claims.messages(claimId),
    refetchInterval: 10_000,
    refetchIntervalInBackground: false,
  })
  const send = useMutation({
    mutationFn: (body: string) => api.claims.send(claimId, body),
    onSuccess: (msg) => {
      queryClient.setQueryData<Message[]>(['messages', claimId], (old) => [...(old ?? []), msg])
      queryClient.invalidateQueries({ queryKey: ['conversations'] })
      setDraft('')
      setError(null)
    },
    onError: (e) => setError(errorMessage(e)),
  })
  const count = messages.data?.length ?? 0
  useEffect(() => {
    endRef.current?.scrollIntoView({ block: 'nearest' })
  }, [count])

  const submit = () => {
    const body = draft.trim()
    if (body && !send.isPending) send.mutate(body)
  }

  return (
    <div className={cn('flex flex-col', className)}>
      <div className="flex-1 space-y-3 overflow-y-auto p-4" aria-live="polite">
        {messages.isPending ? (
          <div className="flex justify-center py-8"><Loader2 className="size-5 animate-spin text-muted-foreground" /></div>
        ) : count === 0 ? (
          <div className="flex flex-col items-center py-8 text-center text-sm text-muted-foreground">
            <MessagesSquare className="mb-2 size-6" />
            {canMessage ? 'No messages yet. Agree on a time and a campus collection point here.' : 'No messages were exchanged.'}
          </div>
        ) : (
          messages.data!.map((m) => (
            <div key={m.id} className={cn('flex flex-col', m.mine ? 'items-end' : 'items-start')}>
              <div
                className={cn(
                  'max-w-[85%] rounded-2xl px-3.5 py-2 text-[15px] whitespace-pre-line',
                  m.mine ? 'rounded-br-md bg-primary text-primary-foreground' : 'rounded-bl-md bg-secondary',
                )}
              >
                {m.body}
              </div>
              <span className="mt-1 text-[11px] text-muted-foreground" title={formatDateTime(m.createdAt)}>
                {m.mine ? 'You' : m.senderName} · {formatTime(m.createdAt)}
              </span>
            </div>
          ))
        )}
        <div ref={endRef} />
      </div>
      {canMessage ? (
        <form
          className="border-t p-3"
          onSubmit={(e) => {
            e.preventDefault()
            submit()
          }}
        >
          {error && <p role="alert" className="mb-2 text-[13px] text-destructive">{error}</p>}
          <div className="flex items-end gap-2">
            <label htmlFor={`msg-${claimId}`} className="sr-only">Message</label>
            <Textarea
              id={`msg-${claimId}`}
              value={draft}
              maxLength={1000}
              rows={1}
              placeholder="Write a message…"
              className="max-h-32 min-h-10 resize-none"
              onChange={(e) => setDraft(e.target.value)}
              onKeyDown={(e) => {
                if (e.key === 'Enter' && !e.shiftKey) {
                  e.preventDefault()
                  submit()
                }
              }}
            />
            <Button type="submit" size="icon" aria-label="Send message" disabled={!draft.trim() || send.isPending}>
              {send.isPending ? <Loader2 className="animate-spin" /> : <Send />}
            </Button>
          </div>
          <p className="mt-1.5 text-[11px] text-muted-foreground">Keep personal contact details out of chat where you can — meet at a collection point.</p>
        </form>
      ) : (
        <p className="border-t px-4 py-3 text-[13px] text-muted-foreground">This conversation is closed.</p>
      )}
    </div>
  )
}
