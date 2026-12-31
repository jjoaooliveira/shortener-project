import { InMemoryWebStorage, type SigninSilentArgs, type User, UserManager, WebStorageStateStore } from 'oidc-client-ts'

import { appUrl, oidcAuthority, oidcClientId, signinCallbackPath } from '../config'

const scopes = [
  'openid',
  'profile',
  'email',
  'resource:create',
  'resource:read',
  'resource:read:list',
  'resource:update',
  'resource:delete',
]

/** Discards the tokens of a renewal that was under way when the session ended: storing them would bring it back. */
class SessionUserManager extends UserManager {
  private endings = 0
  private isRenewalStale = () => false

  override async signinSilent(args?: SigninSilentArgs): Promise<User | null> {
    const endingsBefore = this.endings
    this.isRenewalStale = () => this.endings !== endingsBefore
    try {
      return await super.signinSilent(args)
    } finally {
      this.isRenewalStale = () => false
    }
  }

  override async storeUser(user: User | null): Promise<void> {
    if (!user) {
      this.endings++
    } else if (this.isRenewalStale()) {
      throw new Error('The session ended while it was being renewed')
    }
    await super.storeUser(user)
  }
}

export const userManager = new SessionUserManager({
  authority: oidcAuthority,
  client_id: oidcClientId,
  response_type: 'code',
  scope: scopes.join(' '),
  redirect_uri: `${appUrl}${signinCallbackPath}`,
  silent_redirect_uri: `${appUrl}/silent-callback.html`,
  post_logout_redirect_uri: `${appUrl}/`,
  // Done by renewBeforeExpiration, in ./session.
  automaticSilentRenew: false,
  // Tokens never reach the browser storage, where any injected script could read them later.
  userStore: new WebStorageStateStore({ store: new InMemoryWebStorage() }),
  // Only the state and the PKCE verifier, which have to survive the redirect to the provider.
  stateStore: new WebStorageStateStore({ store: window.sessionStorage }),
})
