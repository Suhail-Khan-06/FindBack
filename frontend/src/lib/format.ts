import type { Category, ClaimStatus, FlagReason, ItemColor, ReportStatus } from './types'

export const CATEGORY_LABELS: Record<Category, string> = {
  WALLETS: 'Wallets & purses',
  ID_CARDS: 'ID cards',
  KEYS: 'Keys',
  ELECTRONICS: 'Electronics',
  BAGS: 'Bags',
  CLOTHING: 'Clothing',
  BOOKS: 'Books & notes',
  ACCESSORIES: 'Accessories',
  OTHER: 'Other',
}

export const CATEGORIES = Object.keys(CATEGORY_LABELS) as Category[]

export const COLOR_LABELS: Record<ItemColor, string> = {
  BLACK: 'Black', WHITE: 'White', GREY: 'Grey', SILVER: 'Silver', GOLD: 'Gold', BLUE: 'Blue', RED: 'Red',
  GREEN: 'Green', YELLOW: 'Yellow', ORANGE: 'Orange', PINK: 'Pink', PURPLE: 'Purple', BROWN: 'Brown',
  BEIGE: 'Beige', MULTICOLOR: 'Multicolour',
}

export const COLOR_SWATCHES: Record<ItemColor, string> = {
  BLACK: '#1f1f1f', WHITE: '#ffffff', GREY: '#8a8a8a', SILVER: '#c4c8cc', GOLD: '#c9a43b', BLUE: '#2f64c9',
  RED: '#cf3b30', GREEN: '#2f8a4f', YELLOW: '#e8c42e', ORANGE: '#e27b24', PINK: '#e47aa6', PURPLE: '#7c4ec4',
  BROWN: '#7a4f2e', BEIGE: '#dccbaa', MULTICOLOR: 'conic-gradient(#cf3b30, #e8c42e, #2f8a4f, #2f64c9, #7c4ec4, #cf3b30)',
}

export const COLORS = Object.keys(COLOR_LABELS) as ItemColor[]

export const STATUS_LABELS: Record<ReportStatus, string> = {
  ACTIVE: 'Active',
  HANDOVER_PENDING: 'Handover pending',
  RETURNED: 'Returned',
  CLOSED: 'Closed',
  ARCHIVED: 'Archived',
  REMOVED: 'Removed',
}

export const CLAIM_STATUS_LABELS: Record<ClaimStatus, string> = {
  PENDING: 'Awaiting review',
  APPROVED: 'Approved',
  REJECTED: 'Not approved',
  WITHDRAWN: 'Withdrawn',
}

export const FLAG_REASON_LABELS: Record<FlagReason, string> = {
  SPAM: 'Spam or advertising',
  INAPPROPRIATE: 'Inappropriate content',
  SUSPICIOUS: 'Suspicious or fraudulent',
  DUPLICATE: 'Duplicate report',
  PRIVACY: 'Exposes private information',
  OTHER: 'Something else',
}

const CAMPUS_TZ = 'Asia/Kolkata'

const dateFmt = new Intl.DateTimeFormat('en-IN', { day: 'numeric', month: 'short', year: 'numeric', timeZone: CAMPUS_TZ })
const dayFmt = new Intl.DateTimeFormat('en-IN', { day: 'numeric', month: 'short', timeZone: CAMPUS_TZ })
const timeFmt = new Intl.DateTimeFormat('en-IN', { hour: 'numeric', minute: '2-digit', timeZone: CAMPUS_TZ })

export function formatDate(iso: string): string {
  return dateFmt.format(new Date(iso))
}

/** "12 Mar, 3:30 pm" or "12 Mar (time unknown)" — the date an item was lost or found, in campus time. */
export function formatOccurred(iso: string, timeKnown: boolean): string {
  const d = new Date(iso)
  return timeKnown ? `${dayFmt.format(d)}, ${timeFmt.format(d)}` : `${dayFmt.format(d)} · time unknown`
}

export function formatDateTime(iso: string): string {
  const d = new Date(iso)
  return `${dateFmt.format(d)}, ${timeFmt.format(d)}`
}

export function formatTime(iso: string): string {
  return timeFmt.format(new Date(iso))
}

const rtf = new Intl.RelativeTimeFormat('en', { numeric: 'auto' })

export function timeAgo(iso: string, now: Date = new Date()): string {
  const seconds = Math.round((new Date(iso).getTime() - now.getTime()) / 1000)
  const abs = Math.abs(seconds)
  if (abs < 45) return 'just now'
  if (abs < 3600) return rtf.format(Math.round(seconds / 60), 'minute')
  if (abs < 86400) return rtf.format(Math.round(seconds / 3600), 'hour')
  if (abs < 86400 * 7) return rtf.format(Math.round(seconds / 86400), 'day')
  return formatDate(iso)
}

/** Today's date in campus time as yyyy-MM-dd (for date inputs and their max attribute). */
export function campusToday(now: Date = new Date()): string {
  return new Intl.DateTimeFormat('en-CA', { timeZone: CAMPUS_TZ }).format(now)
}

export function campusDateTimeParts(iso: string): { date: string; time: string } {
  const d = new Date(iso)
  const date = new Intl.DateTimeFormat('en-CA', { timeZone: CAMPUS_TZ }).format(d)
  const time = new Intl.DateTimeFormat('en-GB', { hour: '2-digit', minute: '2-digit', hourCycle: 'h23', timeZone: CAMPUS_TZ }).format(d)
  return { date, time }
}

export function initials(name: string): string {
  return name
    .split(/\s+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((p) => p[0]?.toUpperCase() ?? '')
    .join('')
}

export function pluralize(n: number, one: string, many = `${one}s`): string {
  return `${n} ${n === 1 ? one : many}`
}

export function percent(score: number): string {
  return `${Math.round(score * 100)}`
}
