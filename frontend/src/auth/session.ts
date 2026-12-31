import type { User } from 'oidc-client-ts'

import { userManager } from './userManager'

let renewal: Promise<User | null> | undefined

/**
 * Gets new tokens without leaving the page: with the refresh token or, when there is none, through the provider's
 * own session. Simultaneous callers share one attempt. Rejects when there is no session to renew.
 */
export function renewSession(): Promise<User | null> {
  renewal ??= userManager.signinSilent().finally(() => {
    renewal = undefined
  })
  return renewal
}

export async function getAccessToken(): Promise<string | undefined> {
  return (await userManager.getUser())?.access_token
}

/** Forgets the tokens in this page. The provider's session is left alone. */
export async function endLocalSession(): Promise<void> {
  await userManager.removeUser()
}
