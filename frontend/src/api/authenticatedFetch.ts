import { endLocalSession, getAccessToken, renewSession } from '../auth/session'
import { ApiError } from './ApiError'

/**
 * Sends the token only to this origin's /api. After a 401 it renews the session once and repeats the request. If the
 * provider refuses, or the API refuses the new token too, the local session ends and the login screen takes over. If the
 * renewal fails for a passing reason, it rejects with a "renewal" error and the session stays, to try again later.
 */
export async function authenticatedFetch(request: Request): Promise<Response> {
  const token = isOwnApi(request.url) ? await getAccessToken() : undefined
  if (!token) {
    return fetch(request)
  }

  // Cloned before sending, because a body can be read only once.
  const repeated = request.clone()
  const response = await fetch(withToken(request, token))
  if (response.status !== 401) {
    return response
  }

  const newToken = await tokenAfterRejection(token)
  if (!newToken) {
    return response
  }

  const secondResponse = await fetch(withToken(repeated, newToken))
  // Only if no one renewed in the meantime: a late answer must not end a newer session.
  if (secondResponse.status === 401 && (await getAccessToken()) === newToken) {
    await endLocalSession()
  }
  return secondResponse
}

async function tokenAfterRejection(rejected: string): Promise<string | undefined> {
  const current = await getAccessToken()
  // Another request already renewed the session, or it has ended: a renewal here would log the person in again.
  if (current !== rejected) {
    return current
  }

  try {
    return (await renewSession())?.access_token
  } catch (error) {
    // Still there: the provider did not refuse it, and the person did not leave in the meantime.
    if (await getAccessToken()) {
      throw new ApiError('renewal', { cause: error })
    }
    return undefined
  }
}

function withToken(request: Request, token: string): Request {
  request.headers.set('Authorization', `Bearer ${token}`)
  return request
}

function isOwnApi(address: string): boolean {
  const url = new URL(address)
  return url.origin === window.location.origin && url.pathname.startsWith('/api/')
}
