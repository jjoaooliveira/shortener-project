import { InMemoryWebStorage, UserManager, WebStorageStateStore } from 'oidc-client-ts'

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

export const userManager = new UserManager({
  authority: oidcAuthority,
  client_id: oidcClientId,
  response_type: 'code',
  scope: scopes.join(' '),
  redirect_uri: `${appUrl}${signinCallbackPath}`,
  silent_redirect_uri: `${appUrl}/silent-callback.html`,
  post_logout_redirect_uri: `${appUrl}/`,
  automaticSilentRenew: true,
  // Tokens never reach the browser storage, where any injected script could read them later.
  userStore: new WebStorageStateStore({ store: new InMemoryWebStorage() }),
  // Only the state and the PKCE verifier, which have to survive the redirect to the provider.
  stateStore: new WebStorageStateStore({ store: window.sessionStorage }),
})
