import { addDays, todayIn } from './dates'

export const periods = [
  { days: 7, label: '7 dias' },
  { days: 30, label: '30 dias' },
  { days: 90, label: '90 dias' },
  { days: 365, label: '12 meses' },
] as const

export type Period = (typeof periods)[number]['days']

export const DEFAULT_PERIOD: Period = 30

/** Anything but one of the periods is the default. */
export function parsePeriod(value: string | null): Period {
  return periods.find(({ days }) => String(days) === value)?.days ?? DEFAULT_PERIOD
}

/** The first and the last day, both included. The last is today in the time zone. */
export function periodRange(period: Period, timeZone: string) {
  const to = todayIn(timeZone)
  return { from: addDays(to, 1 - period), to }
}

/** The query string of the screen. The defaults stay out of it. */
export function filtersSearch(period: Period, includeBots: boolean): string {
  const params = new URLSearchParams()
  if (period !== DEFAULT_PERIOD) {
    params.set('period', String(period))
  }
  if (includeBots) {
    params.set('bots', 'true')
  }
  return params.size > 0 ? `?${params}` : ''
}
