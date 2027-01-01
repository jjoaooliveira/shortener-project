import { keepPreviousData, type QueryClient, queryOptions } from '@tanstack/react-query'

import { toApiError } from '../../api/ApiError'
import { api, unwrap } from '../../api/client'

const PAGE_SIZE = 10

/** Root of every cached page of links. After any write, call refreshLinks. */
export const linksQueryKey = ['links'] as const

/** `page` starts at 1, as the person sees it. */
export function linksPageQueryOptions(page: number, search: string) {
  return queryOptions({
    queryKey: [...linksQueryKey, search, page],
    queryFn: ({ signal }) =>
      unwrap(
        api.GET('/api/customers/me/resources', {
          params: { query: { page: page - 1, size: PAGE_SIZE, sort: ['createdAt,desc'], ...(search && { search }) } },
          signal,
        }),
      ),
    placeholderData: keepPreviousData,
  })
}

/** One link. The object in the key keeps it apart from the pages, whose second item is the text of the search. */
export function linkQueryOptions(id: number) {
  return queryOptions({
    queryKey: [...linksQueryKey, { id }],
    queryFn: ({ signal }) => unwrap(api.GET('/api/resources/{id}', { params: { path: { id } }, signal })),
  })
}

/**
 * Loads the links again after a write. Invalidating alone would reuse a first load still in progress, which may
 * have been answered before the write.
 */
export async function refreshLinks(queryClient: QueryClient): Promise<void> {
  await queryClient.cancelQueries({ queryKey: linksQueryKey })
  await queryClient.invalidateQueries({ queryKey: linksQueryKey })
}

/** A refused write changed nothing, and reading the list again would only spend the rate limit. */
export function changedTheList(error: unknown): boolean {
  return !error || toApiError(error).kind === 'not-found'
}
