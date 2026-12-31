import { ErrorResponse, ErrorTimeout } from 'oidc-client-ts'
import { beforeEach, expect, it, vi } from 'vitest'

import { userManager } from '../auth/userManager'
import { json, problem, rateLimited, stubApi } from '../test/api'
import { createTestUser, testCustomer } from '../test/render'
import { ApiError } from './ApiError'
import { authenticatedFetch } from './authenticatedFetch'
import { api, unwrap } from './client'

const signinSilent = vi.spyOn(userManager, 'signinSilent')
const authorization = (request: Request) => request.headers.get('Authorization')

const unauthorized = () => new Response(null, { status: 401 })
/** Accepts only the renewed token, as the API does after the first one expires. */
const onlyRenewed = (request: Request) =>
  authorization(request) === 'Bearer renewed-token' ? json(testCustomer) : unauthorized()

function renewWith(token: string) {
  signinSilent.mockImplementation(async () => {
    const user = createTestUser({ access_token: token })
    await userManager.storeUser(user)
    return user
  })
}

const getCustomer = () => unwrap(api.GET('/api/customers/me'))

async function failureOf(call: Promise<unknown>): Promise<ApiError> {
  const error: unknown = await call.then(
    () => undefined,
    (reason: unknown) => reason,
  )
  expect(error).toBeInstanceOf(ApiError)
  return error as ApiError
}

beforeEach(async () => {
  signinSilent.mockReset().mockRejectedValue(new ErrorResponse({ error: 'invalid_grant' }))
  await userManager.storeUser(createTestUser())
})

it('should send the token to the API', async () => {
  const requests = stubApi({ 'GET /api/customers/me': () => json(testCustomer) })

  await expect(getCustomer()).resolves.toEqual(testCustomer)

  expect(requests.map(authorization)).toEqual(['Bearer test-token'])
})

it.each(['https://evil.example/api/customers/me', 'http://localhost:8080/api/resources/1', 'http://localhost:5173/abc12345'])(
  'should not send the token to %s',
  async (address) => {
    const requests = stubApi({ [`GET ${new URL(address).pathname}`]: unauthorized })

    await authenticatedFetch(new Request(address))

    expect(requests.map(authorization)).toEqual([null])
    expect(signinSilent).not.toHaveBeenCalled()
  },
)

it('should resolve with nothing when there is no body', async () => {
  stubApi({ 'DELETE /api/resources/1': () => new Response(null, { status: 204 }) })

  await expect(unwrap(api.DELETE('/api/resources/{id}', { params: { path: { id: 1 } } }))).resolves.toBeUndefined()
})

it('should renew once for simultaneous 401 answers and repeat every request', async () => {
  renewWith('renewed-token')
  const requests = stubApi({ 'GET /api/customers/me': onlyRenewed })

  const customers = await Promise.all([getCustomer(), getCustomer(), getCustomer()])

  expect(customers).toEqual([testCustomer, testCustomer, testCustomer])
  expect(signinSilent).toHaveBeenCalledOnce()
  expect(requests).toHaveLength(6)
})

it('should use the token renewed by another request instead of renewing again', async () => {
  const requests = stubApi({
    'GET /api/customers/me': async (request) => {
      await userManager.storeUser(createTestUser({ access_token: 'renewed-token' }))
      return onlyRenewed(request)
    },
  })

  await expect(getCustomer()).resolves.toEqual(testCustomer)

  expect(requests).toHaveLength(2)
  expect(signinSilent).not.toHaveBeenCalled()
})

it('should repeat the body after renewing', async () => {
  renewWith('renewed-token')
  const requests = stubApi({ 'PATCH /api/customers/me': onlyRenewed })

  await unwrap(api.PATCH('/api/customers/me', { body: { name: 'Ana' } }))

  await expect(Promise.all(requests.map((request) => request.json()))).resolves.toEqual([{ name: 'Ana' }, { name: 'Ana' }])
})

it('should end the local session when the provider refuses to renew it', async () => {
  const requests = stubApi({ 'GET /api/customers/me': unauthorized })

  const errors = await Promise.all([failureOf(getCustomer()), failureOf(getCustomer())])

  expect(errors.map(({ kind }) => kind)).toEqual(['unauthorized', 'unauthorized'])
  expect(signinSilent).toHaveBeenCalledOnce()
  expect(requests).toHaveLength(2)
  await expect(userManager.getUser()).resolves.toBeNull()
})

it.each([
  ['a network failure', new TypeError('Failed to fetch')],
  ['a timeout', new ErrorTimeout('Network timed out')],
  ['a 5xx without an OAuth error', new Error('Bad Gateway (502)')],
  ['an error inside the provider', new ErrorResponse({ error: 'server_error' })],
])('should keep the session after %s in the renewal, and renew at the next call', async (_, failure) => {
  signinSilent.mockRejectedValue(failure)
  stubApi({ 'GET /api/customers/me': onlyRenewed })

  const error = await failureOf(getCustomer())

  expect(error).toMatchObject({ kind: 'renewal', message: expect.stringContaining('Tente de novo') as string })
  await expect(userManager.getUser()).resolves.not.toBeNull()

  renewWith('renewed-token')
  await expect(getCustomer()).resolves.toEqual(testCustomer)
})

it('should end the local session when the renewed token is refused too', async () => {
  renewWith('refused-token')
  const requests = stubApi({ 'GET /api/customers/me': unauthorized })

  expect((await failureOf(getCustomer())).kind).toBe('unauthorized')

  expect(requests).toHaveLength(2)
  await expect(userManager.getUser()).resolves.toBeNull()
})

it('should not log in again because of an answer that arrives after the logout', async () => {
  stubApi({
    'GET /api/customers/me': async () => {
      await userManager.removeUser()
      return unauthorized()
    },
  })

  expect((await failureOf(getCustomer())).kind).toBe('unauthorized')

  expect(signinSilent).not.toHaveBeenCalled()
})

it('should keep the explanation of a ProblemDetail only as data', async () => {
  stubApi({ 'GET /api/customers/me': () => problem(400, 'Token without an email') })

  expect(await failureOf(getCustomer())).toMatchObject({
    kind: 'invalid',
    status: 400,
    detail: 'Token without an email',
    message: 'Os dados enviados não são válidos.',
  })
})

it.each([
  [403, 'forbidden'],
  [404, 'not-found'],
  [502, 'server'],
  [418, 'unexpected'],
])('should describe a %i without a body as %s', async (status, kind) => {
  stubApi({ 'GET /api/customers/me': () => new Response(null, { status }) })

  const error = await failureOf(getCustomer())

  expect(error).toMatchObject({ kind, status, detail: undefined })
  expect(error.message).not.toBe('')
})

it.each([
  ['a number of seconds', '12'],
  ['a date', new Date(1_800_000_012_000).toUTCString()],
])('should read Retry-After as %s', async (_, header) => {
  vi.spyOn(Date, 'now').mockReturnValue(1_800_000_000_000)
  stubApi({
    'GET /api/customers/me': () => new Response(null, { status: 429, headers: { 'Retry-After': header } }),
  })

  expect(await failureOf(getCustomer())).toMatchObject({ kind: 'rate-limited', retryAt: 1_800_000_012_000 })
})

it('should describe the API rate limit answer', async () => {
  stubApi({ 'GET /api/customers/me': () => rateLimited(3) })

  const error = await failureOf(getCustomer())

  expect(error.kind).toBe('rate-limited')
  expect(error.detail).toBeUndefined()
})

it('should report a connection failure', async () => {
  stubApi({ 'GET /api/customers/me': () => Promise.reject(new TypeError('Failed to fetch')) })

  const error = await failureOf(getCustomer())

  expect(error.kind).toBe('network')
  expect(error.status).toBeUndefined()
})

it('should report a success that is not JSON', async () => {
  stubApi({ 'GET /api/customers/me': () => new Response('<html></html>') })

  expect((await failureOf(getCustomer())).kind).toBe('unexpected')
})
