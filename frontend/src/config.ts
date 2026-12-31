// "||" and not "??": an empty variable also means the default.
export const oidcAuthority =
  import.meta.env.VITE_OIDC_AUTHORITY || 'http://localhost:8180/realms/shortener'
export const oidcClientId = import.meta.env.VITE_OIDC_CLIENT_ID || 'shortener-frontend'

/** Where the application is served, without the trailing slash: "/app". */
export const basePath = import.meta.env.BASE_URL.replace(/\/$/, '')
export const appUrl = `${window.location.origin}${basePath}`

/** Relative to {@link basePath}. */
export const signinCallbackPath = '/auth/callback'
