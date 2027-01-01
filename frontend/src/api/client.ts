import createClient from 'openapi-fetch'

import { errorFromResponse, toApiError } from './ApiError'
import { authenticatedFetch } from './authenticatedFetch'
import type { components, paths } from './schema'

type Schemas = components['schemas']
export type ShortLink = Schemas['EntityModelResourceDTO']
/** What to change in a link: absent fields stay as they are, and null removes the title or the expiration. */
export type LinkChanges = Schemas['UpdateResourceRequest']
export type ShortLinkPage = Schemas['PagedModelEntityModelResourceDTO']
export type Statistics = Schemas['EntityModelStatisticsDTO']
export type DayClicks = Schemas['DayClicksDTO']
export type Customer = Schemas['EntityModelCustomerDTO']

/**
 * Typed by the API contract. Build every address from the contract paths: the HAL links are absolute and may point to
 * another origin. The only one to use is `_links.short.href`, to show and copy.
 */
export const api = createClient<paths>({ baseUrl: window.location.origin, fetch: authenticatedFetch })

interface ApiResult<T> {
  data?: T
  error?: unknown
  response: Response
}

/** Resolves with the body of a successful call and rejects with an ApiError for any failure. */
export async function unwrap<T>(call: Promise<ApiResult<T>>): Promise<T> {
  let result: ApiResult<T>
  try {
    result = await call
  } catch (error) {
    // A cancelled call is not a failure to show, and TanStack Query recognizes it by itself.
    throw error instanceof DOMException && error.name === 'AbortError' ? error : toApiError(error)
  }

  if (!result.response.ok) {
    throw errorFromResponse(result.response, result.error)
  }
  return result.data as T
}
