import { afterEach, describe, expect, it, vi } from 'vitest'

import { addDays, formatFullDate, formatMonthYear } from './dates'
import { axisTicks, formatShare } from './numbers'
import { filtersSearch, parsePeriod, periodRange } from './period'

afterEach(() => {
  vi.useRealTimers()
})

describe('period', () => {
  it.each([null, '', '8', '030', '-7', 'abc'])('should use the default for %j', (value) => {
    expect(parsePeriod(value)).toBe(30)
  })

  it('should keep only what differs from the defaults in the address', () => {
    expect(filtersSearch(30, false)).toBe('')
    expect(filtersSearch(365, true)).toBe('?period=365&bots=true')
    expect(parsePeriod('365')).toBe(365)
  })

  it('should end today in the time zone, counting both ends', () => {
    vi.useFakeTimers({ now: new Date('2027-01-01T01:00:00Z') })

    expect(periodRange(7, 'America/Sao_Paulo')).toEqual({ from: '2026-12-25', to: '2026-12-31' })
    expect(periodRange(7, 'UTC')).toEqual({ from: '2026-12-26', to: '2027-01-01' })
    expect(periodRange(365, 'UTC')).toEqual({ from: '2026-01-02', to: '2027-01-01' })
  })
})

describe('dates', () => {
  it('should keep the day whatever the time zone of the browser', () => {
    expect(formatFullDate('2026-12-03')).toBe('3 de dezembro de 2026')
    expect(formatMonthYear('2026-12-01')).toBe('dez/26')
    expect(addDays('2028-02-28', 1)).toBe('2028-02-29')
  })
})

describe('numbers', () => {
  it.each([
    [0, [0, 1]],
    [3, [0, 1, 2, 3]],
    [9, [0, 5, 10]],
    [120, [0, 50, 100, 150]],
  ])('should give round ticks up to %i', (max, ticks) => {
    expect(axisTicks(max)).toEqual(ticks)
  })

  it('should not show a small share as zero', () => {
    expect(formatShare(1, 1000)).toBe('<1%')
    expect(formatShare(0, 1000)).toBe('0%')
    expect(formatShare(1, 3)).toBe('33%')
  })
})
