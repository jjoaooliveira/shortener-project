// A date here is a calendar day, "YYYY-MM-DD", without a time zone. JavaScript reads it as midnight in UTC, so it is
// also formatted in UTC: in the zone of the browser it could become the day before.
const DAY_MS = 24 * 60 * 60 * 1000

const dayMonth = new Intl.DateTimeFormat('pt-BR', { day: '2-digit', month: '2-digit', timeZone: 'UTC' })
const fullDate = new Intl.DateTimeFormat('pt-BR', { dateStyle: 'long', timeZone: 'UTC' })
const shortMonth = new Intl.DateTimeFormat('pt-BR', { month: 'short', timeZone: 'UTC' })

/** The time zone of the browser, or UTC when it does not know. */
export function browserTimeZone(): string {
  const { timeZone } = new Intl.DateTimeFormat().resolvedOptions()
  return !timeZone || timeZone === 'Etc/Unknown' ? 'UTC' : timeZone
}

export function todayIn(timeZone: string): string {
  const parts = new Intl.DateTimeFormat('en-US', {
    timeZone,
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
  }).formatToParts(new Date())
  const part = (wanted: string) => parts.find(({ type }) => type === wanted)!.value
  return `${part('year')}-${part('month')}-${part('day')}`
}

export function addDays(date: string, days: number): string {
  return new Date(Date.parse(date) + days * DAY_MS).toISOString().slice(0, 10)
}

/** "03/12" */
export function formatDayMonth(date: string): string {
  return dayMonth.format(new Date(date))
}

/** "3 de dezembro de 2026" */
export function formatFullDate(date: string): string {
  return fullDate.format(new Date(date))
}

/** "dez/26" */
export function formatMonthYear(date: string): string {
  return `${shortMonth.format(new Date(date)).replace('.', '')}/${date.slice(2, 4)}`
}
