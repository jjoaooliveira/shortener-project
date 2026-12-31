import { expect, it, vi } from 'vitest'

import { userManager } from '../auth/userManager'
import { createTestUser } from '../test/render'
import { ApiError, type ApiErrorKind } from './ApiError'
import { clearCacheWhenUserChanges, createQueryClient } from './queryClient'

it.each<[ApiErrorKind, number]>([
  ['invalid', 1],
  ['unauthorized', 1],
  ['renewal', 1],
  ['forbidden', 1],
  ['not-found', 1],
  ['rate-limited', 1],
  ['server', 3],
  ['network', 3],
])('should make a query that fails with %s run %i time(s)', async (kind, times) => {
  const queryFn = vi.fn(() => Promise.reject(new ApiError(kind)))

  await expect(createQueryClient().fetchQuery({ queryKey: ['x'], queryFn, retryDelay: 0 })).rejects.toThrow()

  expect(queryFn).toHaveBeenCalledTimes(times)
})

it('should clear the cache when the person leaves or changes, but not when the token is renewed', async () => {
  const queryClient = createQueryClient()
  const stop = clearCacheWhenUserChanges(queryClient, userManager)
  const user = createTestUser()
  const other = createTestUser({ profile: { ...user.profile, sub: 'other' } })
  const cached = () => queryClient.getQueryData(['x'])

  await userManager.events.load(user)
  queryClient.setQueryData(['x'], 'data')
  await userManager.events.load(createTestUser({ access_token: 'renewed-token' }))
  expect(cached()).toBe('data')

  await userManager.events.load(other)
  expect(cached()).toBeUndefined()

  queryClient.setQueryData(['x'], 'data')
  await userManager.removeUser()
  expect(cached()).toBeUndefined()
  stop()
})
