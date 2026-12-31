import { expect, it, vi } from 'vitest'

import { createTestUser } from '../test/render'
import { endLocalSession, renewSession } from './session'
import { userManager } from './userManager'

const authority = 'http://localhost:8180/realms/shortener'

/** Answers the renewal, through the library, only when the test asks for it. */
function stubProvider() {
  let answer: (response: Response) => void = () => {}
  const token = vi.fn(() => new Promise<Response>((resolve) => (answer = resolve)))
  vi.stubGlobal('fetch', (input: RequestInfo | URL) =>
    (input instanceof Request ? input.url : input.toString()).endsWith('/token')
      ? token()
      : Promise.resolve(Response.json({ issuer: authority, token_endpoint: `${authority}/token` })),
  )
  return { token, answer: (response: Response) => answer(response) }
}

const newTokens = () => Response.json({ access_token: 'renewed-token', token_type: 'Bearer', expires_in: 300 })

it('should store the renewed token', async () => {
  const provider = stubProvider()
  await userManager.storeUser(createTestUser())

  const renewal = renewSession()
  await vi.waitFor(() => expect(provider.token).toHaveBeenCalledOnce())
  provider.answer(newTokens())

  await expect(renewal).resolves.toMatchObject({ access_token: 'renewed-token' })
  expect((await userManager.getUser())?.access_token).toBe('renewed-token')
})

it('should not bring the session back when it ends during the renewal', async () => {
  const provider = stubProvider()
  const loaded = vi.fn()
  const stop = userManager.events.addUserLoaded(loaded)
  await userManager.storeUser(createTestUser())
  const renewal = renewSession()
  await vi.waitFor(() => expect(provider.token).toHaveBeenCalledOnce())

  await endLocalSession()
  provider.answer(newTokens())

  await expect(renewal).rejects.toThrow('The session ended')
  await expect(userManager.getUser()).resolves.toBeNull()
  expect(loaded).not.toHaveBeenCalled()
  stop()
})

it.each([
  [Response.json({ error: 'invalid_grant', error_description: 'Session not active' }, { status: 400 }), true],
  [Response.json({ error: 'unknown_error' }, { status: 500 }), false],
  [new Response('<html></html>', { status: 503, headers: { 'Content-Type': 'text/html' } }), false],
])('should read the answer of the provider: case %#', async (response, ended) => {
  const provider = stubProvider()
  await userManager.storeUser(createTestUser())

  const renewal = renewSession()
  await vi.waitFor(() => expect(provider.token).toHaveBeenCalledOnce())
  provider.answer(response)

  await expect(renewal).rejects.toThrow()
  expect((await userManager.getUser()) === null).toBe(ended)
})
