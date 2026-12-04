import { CheckCircle2, Clock, Handshake, Search, Sparkles } from 'lucide-react'
import { Badge } from '@/components/ui/badge'
import { CLAIM_STATUS_LABELS, STATUS_LABELS } from '@/lib/format'
import type { ClaimStatus, MatchTier, ReportStatus, ReportType } from '@/lib/types'

export function TypeBadge({ type }: { type: ReportType }) {
  return type === 'LOST' ? (
    <Badge variant="lost"><Search />Lost</Badge>
  ) : (
    <Badge variant="found"><Sparkles />Found</Badge>
  )
}

export function StatusBadge({ status }: { status: ReportStatus }) {
  switch (status) {
    case 'ACTIVE':
      return null
    case 'HANDOVER_PENDING':
      return <Badge variant="warning"><Handshake />{STATUS_LABELS[status]}</Badge>
    case 'RETURNED':
      return <Badge variant="returned"><CheckCircle2 />{STATUS_LABELS[status]}</Badge>
    case 'REMOVED':
      return <Badge variant="danger">{STATUS_LABELS[status]}</Badge>
    default:
      return <Badge variant="neutral">{STATUS_LABELS[status]}</Badge>
  }
}

export function ClaimStatusBadge({ status, handoverComplete }: { status: ClaimStatus; handoverComplete?: boolean }) {
  if (status === 'APPROVED' && handoverComplete) return <Badge variant="returned"><CheckCircle2 />Returned</Badge>
  switch (status) {
    case 'PENDING':
      return <Badge variant="warning"><Clock />{CLAIM_STATUS_LABELS[status]}</Badge>
    case 'APPROVED':
      return <Badge variant="success"><CheckCircle2 />{CLAIM_STATUS_LABELS[status]}</Badge>
    case 'REJECTED':
      return <Badge variant="danger">{CLAIM_STATUS_LABELS[status]}</Badge>
    default:
      return <Badge variant="neutral">{CLAIM_STATUS_LABELS[status]}</Badge>
  }
}

export function TierBadge({ tier, label }: { tier: MatchTier; label: string }) {
  const variant = tier === 'STRONG' ? 'found' : tier === 'POSSIBLE' ? 'warning' : 'neutral'
  return <Badge variant={variant}>{label}</Badge>
}
