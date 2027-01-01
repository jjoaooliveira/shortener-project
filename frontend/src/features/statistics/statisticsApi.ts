import { keepPreviousData, queryOptions } from '@tanstack/react-query'

import { api, unwrap } from '../../api/client'
import { type Period, periodRange } from './period'

export interface StatisticsFilters {
  period: Period
  timeZone: string
  includeBots: boolean
}

/**
 * The observer must belong to a single link: the previous data stays on the screen while another period loads, and
 * would otherwise cross from one link to the next.
 */
export function statisticsQueryOptions(id: number, { period, timeZone, includeBots }: StatisticsFilters) {
  return queryOptions({
    queryKey: ['statistics', id, period, timeZone, includeBots],
    // The dates are not in the key: after midnight, the next refetch already asks for the new day.
    queryFn: ({ signal }) =>
      unwrap(
        api.GET('/api/resources/{id}/statistics', {
          params: { path: { id }, query: { ...periodRange(period, timeZone), timeZone, includeBots } },
          signal,
        }),
      ),
    placeholderData: keepPreviousData,
    // Clicks come without any action here. Coming back to the screen or to the window after this time reads them again,
    // and there is no polling, which would spend the rate limit.
    staleTime: 30_000,
    // Whoever comes back later sees the loading, and not old numbers.
    gcTime: 60_000,
  })
}
