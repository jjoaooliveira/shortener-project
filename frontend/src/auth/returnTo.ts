import { signinCallbackPath } from '../config'

/** Accepts only a path inside the application, so that a login never ends on another site. */
export function safeReturnTo(value: unknown): string {
  if (typeof value !== 'string' || !value.startsWith('/')) {
    return '/'
  }

  try {
    // The browser's own parser, since "//host" and "/\host" also mean another site.
    const url = new URL(value, window.location.origin)
    const path = url.pathname + url.search + url.hash
    // "/.//host" parses as this origin but leaves "//host" as the path.
    return url.origin === window.location.origin &&
      !path.startsWith('//') &&
      url.pathname !== signinCallbackPath
      ? path
      : '/'
  } catch {
    return '/'
  }
}
