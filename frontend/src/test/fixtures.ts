import type { ClaimDetail, Match, ReportDetail, ReportSummary } from '@/lib/types'

export function summary(overrides: Partial<ReportSummary> = {}): ReportSummary {
  return {
    id: 10, type: 'FOUND', status: 'ACTIVE', title: 'Blue Wildcraft backpack', category: 'BAGS', brand: 'Wildcraft',
    color: 'BLUE', location: { code: 'CANTEEN', name: 'Central Canteen', zone: 'Central' },
    occurredAt: '2026-03-12T07:30:00Z', timeKnown: true, photoUrl: null,
    descriptionPreview: 'Left on a canteen chair after lunch.', createdAt: '2026-03-12T09:30:00Z', ...overrides,
  }
}

export function detail(overrides: Partial<ReportDetail> = {}): ReportDetail {
  return {
    id: 10, type: 'FOUND', status: 'ACTIVE', title: 'Blue Wildcraft backpack', category: 'BAGS', brand: 'Wildcraft',
    color: 'BLUE', description: 'Left on a canteen chair after lunch. Has a laptop sleeve.',
    location: { code: 'CANTEEN', name: 'Central Canteen', zone: 'Central' }, locationDetail: null,
    occurredAt: '2026-03-12T07:30:00Z', timeKnown: true, photoUrl: null, reporterName: 'Arjun N.',
    viewerIsOwner: false, verificationQuestion: 'What is inside the front pocket?', privateNotes: null,
    statusNote: null, resolvedAt: null, createdAt: '2026-03-12T09:30:00Z', updatedAt: '2026-03-12T09:30:00Z',
    ...overrides,
  }
}

export function match(overrides: Partial<Match> = {}): Match {
  return {
    report: summary(), score: 0.912, tier: 'STRONG', tierLabel: 'Strong potential match',
    components: { text: 0.8, location: 1, time: 1, attributes: 1, categoryFactor: 1 },
    matching: ['Same category (Bags)', 'Same brand (Wildcraft)'], conflicting: [], unknown: [],
    summary: 'Strong potential match: same category and location.', ...overrides,
  }
}

export function claim(overrides: Partial<ClaimDetail> = {}): ClaimDetail {
  return {
    id: 5, status: 'PENDING', item: summary(), verificationQuestion: 'What is inside the front pocket?',
    verificationAnswer: 'A physics record and a red keychain', supportingDetails: null, lostReport: null,
    claimantName: 'Meera P.', finderName: 'Arjun N.', decisionNote: null, decidedAt: null,
    handover: { finderConfirmed: false, claimantConfirmed: false, completedAt: null }, viewerRole: 'FINDER',
    actions: { canApprove: true, canReject: true, canWithdraw: false, canConfirmHandover: false, canMessage: true },
    collectionPoints: [{ code: 'LIBRARY', name: 'Central Library' }], createdAt: '2026-03-12T10:00:00Z',
    ...overrides,
  }
}
