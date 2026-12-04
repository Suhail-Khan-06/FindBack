import { describe, expect, it } from 'vitest'
import { niceTicks } from './chart'
import { campusToday, formatOccurred, timeAgo } from './format'
import { ImageError, scaledSize, validateImageFile } from './image'
import { safeNext } from './navigation'
import { containsSensitiveData } from './privacy'

describe('safeNext (open-redirect guard)', () => {
  it.each([
    ['/items/4', '/items/4'],
    ['/browse?q=wallet', '/browse?q=wallet'],
    [null, '/dashboard'],
    ['https://evil.example', '/dashboard'],
    ['//evil.example', '/dashboard'],
    ['/\\evil.example', '/dashboard'],
    ['javascript:alert(1)', '/dashboard'],
  ])('%s → %s', (input, expected) => {
    expect(safeNext(input)).toBe(expected)
  })
})

describe('containsSensitiveData mirrors the server guard', () => {
  it.each([
    'Call me on 98765 43210',
    'email asha.menon@college.edu',
    'Aadhaar 1234 5678 9012',
    '+91-98765-43210',
  ])('flags %s', (text) => expect(containsSensitiveData(text)).toBe(true))

  // Digits glued to letters (model numbers such as WH1000XM4) are deliberately allowed, as on the server.
  it.each(['Blue backpack with a red keychain', 'Lost near Block 3 at 4:30 pm', 'Room 204', 'Sony WH1000XM4', null, undefined, ''])(
    'allows %s',
    (text) => expect(containsSensitiveData(text)).toBe(false),
  )
})

describe('image preparation', () => {
  it('scales the longest side down to 1600 px and keeps the aspect ratio', () => {
    expect(scaledSize(4000, 3000)).toEqual({ width: 1600, height: 1200 })
    expect(scaledSize(1080, 1920)).toEqual({ width: 900, height: 1600 })
    expect(scaledSize(800, 600)).toEqual({ width: 800, height: 600 })
  })

  it('rejects unsupported types and oversized files before any upload', () => {
    expect(() => validateImageFile(new File(['x'], 'a.gif', { type: 'image/gif' }))).toThrow(ImageError)
    const big = new File([new Uint8Array(16 * 1024 * 1024)], 'big.jpg', { type: 'image/jpeg' })
    expect(() => validateImageFile(big)).toThrow(/15 MB/)
    expect(() => validateImageFile(new File(['x'], 'ok.png', { type: 'image/png' }))).not.toThrow()
  })
})

describe('chart ticks', () => {
  it('produces round ticks that cover the maximum', () => {
    expect(niceTicks(1)).toEqual([0, 1])
    expect(niceTicks(7)).toEqual([0, 2, 4, 6, 8])
    expect(niceTicks(13)).toEqual([0, 5, 10, 15])
    expect(niceTicks(0).at(-1)).toBeGreaterThan(0)
  })
})

describe('dates in campus time (Asia/Kolkata)', () => {
  it('formats occurrence with or without a known time', () => {
    expect(formatOccurred('2026-03-12T10:00:00Z', true)).toMatch(/12 Mar, 3:30\s?pm/i)
    expect(formatOccurred('2026-03-12T06:30:00Z', false)).toBe('12 Mar · time unknown')
  })

  it('uses the campus date, not UTC, near midnight', () => {
    expect(campusToday(new Date('2026-03-12T20:00:00Z'))).toBe('2026-03-13')
  })

  it('describes recent times relatively', () => {
    const now = new Date('2026-03-12T10:00:00Z')
    expect(timeAgo('2026-03-12T09:59:50Z', now)).toBe('just now')
    expect(timeAgo('2026-03-12T07:00:00Z', now)).toBe('3 hours ago')
    expect(timeAgo('2026-03-10T10:00:00Z', now)).toBe('2 days ago')
  })
})
