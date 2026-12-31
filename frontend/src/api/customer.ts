import { queryOptions } from '@tanstack/react-query'

import { api, unwrap } from './client'

/** Shared by the header and the profile. After an edit, write the answer with setQueryData under this queryKey. */
export const customerQueryOptions = queryOptions({
  queryKey: ['customer', 'me'],
  queryFn: ({ signal }) => unwrap(api.GET('/api/customers/me', { signal })),
})
