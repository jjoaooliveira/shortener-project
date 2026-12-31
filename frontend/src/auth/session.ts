import { ErrorResponse, type User } from 'oidc-client-ts'

import { userManager } from './userManager'

/** OAuth and OpenID Connect codes that mean "this session cannot go on". Any other failure may pass by itself. */
const refusals = new Set([
  'invalid_grant',
  'login_required',
  'interaction_required',
  'consent_required',
  'account_selection_required',
  'access_denied',
  'invalid_client',
  'unauthorized_client',
])

let renewal: Promise<User | null> | undefined

/**
 * Gets new tokens without leaving the page: with the refresh token or, when there is none, through the provider's
 * own session. Simultaneous callers share one attempt. When the provider refuses, the local session ends; after a
 * network failure, a timeout or an error inside the provider it stays, and a later call can try again. Rejects in
 * both cases.
 */
export function renewSession(): Promise<User | null> {
  renewal ??= renew().finally(() => {
    renewal = undefined
  })
  return renewal
}

async function renew(): Promise<User | null> {
  try {
    return await userManager.signinSilent()
  } catch (error) {
    // Without a user it was only the question asked when the page opens, and there is nothing to end.
    if (isRefusal(error) && (await getAccessToken())) {
      await endLocalSession()
    }
    throw error
  }
}

function isRefusal(error: unknown): boolean {
  return error instanceof ErrorResponse && error.error !== null && refusals.has(error.error)
}

/**
 * Renews a little before the token expires. It takes the place of the library's automaticSilentRenew, which would not
 * share the attempt with the other callers and could still retry after the session ended. After a passing failure the
 * next call to the API tries again. Returns a function that stops it.
 */
export function renewBeforeExpiration(): () => void {
  return userManager.events.addAccessTokenExpiring(() => {
    renewSession().catch(() => undefined)
  })
}

export async function getAccessToken(): Promise<string | undefined> {
  return (await userManager.getUser())?.access_token
}

/** Forgets the tokens in this page. The provider's session is left alone. */
export async function endLocalSession(): Promise<void> {
  await userManager.removeUser()
}
