// Mirrors the backend DTOs (com.findback.*). Keep in sync with the OpenAPI spec at /api/openapi.

export type Role = 'USER' | 'ADMIN'
export type ReportType = 'LOST' | 'FOUND'
export type ReportStatus = 'ACTIVE' | 'HANDOVER_PENDING' | 'RETURNED' | 'CLOSED' | 'ARCHIVED' | 'REMOVED'
export type Category =
  | 'WALLETS' | 'ID_CARDS' | 'KEYS' | 'ELECTRONICS' | 'BAGS' | 'CLOTHING' | 'BOOKS' | 'ACCESSORIES' | 'OTHER'
export type ItemColor =
  | 'BLACK' | 'WHITE' | 'GREY' | 'SILVER' | 'GOLD' | 'BLUE' | 'RED' | 'GREEN' | 'YELLOW' | 'ORANGE' | 'PINK'
  | 'PURPLE' | 'BROWN' | 'BEIGE' | 'MULTICOLOR'
export type SearchSort = 'NEWEST' | 'OLDEST' | 'RECENTLY_OCCURRED' | 'RELEVANCE'
export type ClaimStatus = 'PENDING' | 'APPROVED' | 'REJECTED' | 'WITHDRAWN'
export type ViewerRole = 'FINDER' | 'CLAIMANT' | 'MODERATOR'
export type MatchTier = 'STRONG' | 'POSSIBLE' | 'WEAK'
export type NotificationType =
  | 'MATCH_FOUND' | 'CLAIM_RECEIVED' | 'CLAIM_APPROVED' | 'CLAIM_REJECTED' | 'CLAIM_WITHDRAWN'
  | 'HANDOVER_CONFIRMED' | 'ITEM_RETURNED' | 'NEW_MESSAGE' | 'MODERATION'
export type FlagReason = 'SPAM' | 'INAPPROPRIATE' | 'SUSPICIOUS' | 'DUPLICATE' | 'PRIVACY' | 'OTHER'
export type FlagStatus = 'OPEN' | 'RESOLVED' | 'DISMISSED'
export type UserStatus = 'ACTIVE' | 'SUSPENDED'

export interface User {
  id: number
  email: string
  displayName: string
  role: Role
}

export interface Page<T> {
  content: T[]
  page: number
  size: number
  totalElements: number
  totalPages: number
}

/** Search results: broad queries stop counting at 1,000 and set `totalIsLowerBound`. */
export interface SearchPage<T> extends Page<T> {
  totalIsLowerBound: boolean
}

export interface CampusLocation {
  code: string
  name: string
  zone: string
  collectionPoint: boolean
}

export interface LocationRef {
  code: string
  name: string
  zone: string
}

export interface ReportSummary {
  id: number
  type: ReportType
  status: ReportStatus
  title: string
  category: Category
  brand: string | null
  color: ItemColor | null
  location: LocationRef
  occurredAt: string
  timeKnown: boolean
  photoUrl: string | null
  descriptionPreview: string
  createdAt: string
}

export interface ReportDetail {
  id: number
  type: ReportType
  status: ReportStatus
  title: string
  category: Category
  brand: string | null
  color: ItemColor | null
  description: string
  location: LocationRef
  locationDetail: string | null
  occurredAt: string
  timeKnown: boolean
  photoUrl: string | null
  reporterName: string
  viewerIsOwner: boolean
  verificationQuestion: string | null
  privateNotes: string | null
  statusNote: string | null
  resolvedAt: string | null
  createdAt: string
  updatedAt: string
}

export interface ReportFormPayload {
  title: string
  category: Category
  brand: string | null
  color: ItemColor | null
  description: string
  locationCode: string
  locationDetail: string | null
  occurredDate: string
  occurredTime: string | null
  verificationQuestion: string | null
  privateNotes: string | null
}

export interface MatchComponents {
  text: number
  location: number
  time: number
  attributes: number
  categoryFactor: number
}

export interface Match {
  report: ReportSummary
  score: number
  tier: MatchTier
  tierLabel: string
  components: MatchComponents
  matching: string[]
  conflicting: string[]
  unknown: string[]
  summary: string
}

export interface ClaimSummary {
  id: number
  status: ClaimStatus
  item: ReportSummary
  claimantName: string
  finderName: string
  viewerRole: ViewerRole
  handoverComplete: boolean
  createdAt: string
  updatedAt: string
}

export interface ClaimDetail {
  id: number
  status: ClaimStatus
  item: ReportSummary
  verificationQuestion: string | null
  verificationAnswer: string
  supportingDetails: string | null
  lostReport: ReportSummary | null
  claimantName: string
  finderName: string
  decisionNote: string | null
  decidedAt: string | null
  handover: { finderConfirmed: boolean; claimantConfirmed: boolean; completedAt: string | null }
  viewerRole: ViewerRole
  actions: {
    canApprove: boolean
    canReject: boolean
    canWithdraw: boolean
    canConfirmHandover: boolean
    canMessage: boolean
  }
  collectionPoints: { code: string; name: string }[]
  createdAt: string
}

export interface Message {
  id: number
  senderName: string
  mine: boolean
  body: string
  createdAt: string
}

export interface Conversation {
  claimId: number
  status: ClaimStatus
  itemId: number
  itemTitle: string
  otherPartyName: string
  viewerRole: ViewerRole
  lastMessage: string | null
  lastActivityAt: string
  handoverComplete: boolean
}

export interface AppNotification {
  id: number
  type: NotificationType
  title: string
  body: string
  link: string | null
  read: boolean
  createdAt: string
}

export interface Dashboard {
  activeLost: number
  activeFound: number
  suggestedMatches: number
  claimsToReview: number
  myPendingClaims: number
  handoversInProgress: number
  unreadNotifications: number
  returnedItems: number
  activeReports: { report: ReportSummary; matchCount: number; pendingClaims: number }[]
  recentActivity: AppNotification[]
}

export interface Recovery {
  claimId: number
  item: ReportSummary
  role: 'FINDER' | 'OWNER'
  otherPartyName: string
  reportedAt: string
  completedAt: string
  hoursToRecovery: number
}

export interface PublicStats {
  activeLost: number
  activeFound: number
  recoveries: number
}

export interface AdminStats {
  users: number
  suspendedUsers: number
  lostReports: number
  foundReports: number
  activeLost: number
  activeFound: number
  recoveries: number
  pendingClaims: number
  pendingHandovers: number
  rejectedClaims: number
  openFlags: number
  removedReports: number
  averageHoursToRecovery: number | null
  weekly: { weekStart: string; reports: number; recoveries: number }[]
  categories: { category: Category; lost: number; found: number }[]
}

export interface Flag {
  id: number
  report: ReportSummary
  reportOwnerName: string
  reporterName: string
  reason: FlagReason
  details: string | null
  status: FlagStatus
  resolutionNote: string | null
  createdAt: string
}

export interface AdminUser {
  id: number
  email: string
  displayName: string
  role: Role
  status: UserStatus
  suspensionReason: string | null
  createdAt: string
  lastLoginAt: string | null
}

export interface AdminReport {
  report: ReportSummary
  ownerId: number
  ownerName: string
  statusNote: string | null
}

export interface AuditEntry {
  id: number
  actorId: number | null
  actorName: string
  action: string
  targetType: string
  targetId: number | null
  details: string | null
  createdAt: string
}
