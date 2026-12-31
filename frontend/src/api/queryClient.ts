import { QueryClient } from '@tanstack/react-query'
import type { UserManager } from 'oidc-client-ts'

import { toApiError } from './ApiError'

const MAX_RETRIES = 2

export function createQueryClient(): QueryClient {
  return new QueryClient({
    defaultOptions: {
      queries: {
        staleTime: 30_000,
        // "online" would leave a query waiting forever, without an error to show, when the connection drops.
        networkMode: 'always',
        refetchOnReconnect: true,
        retry: (failures, error) => {
          const { kind } = toApiError(error)
          return failures < MAX_RETRIES && (kind === 'network' || kind === 'server')
        },
      },
      mutations: { networkMode: 'always' },
    },
  })
}

/** Keeps the data of one person from being shown to the next. Returns a function that stops it. */
export function clearCacheWhenUserChanges(queryClient: QueryClient, { events }: UserManager): () => void {
  let currentUser: string | undefined

  const removeLoaded = events.addUserLoaded(({ profile }) => {
    if (currentUser !== undefined && currentUser !== profile.sub) {
      queryClient.clear()
    }
    currentUser = profile.sub
  })
  const removeUnloaded = events.addUserUnloaded(() => {
    currentUser = undefined
    queryClient.clear()
  })

  return () => {
    removeLoaded()
    removeUnloaded()
  }
}
