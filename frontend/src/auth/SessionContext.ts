import { createContext, use } from 'react'

export interface SessionUser {
  /** The "sub" claim: the only stable identifier. */
  id: string
  /** From the token. The name kept by the API can be newer: see customerQueryOptions. */
  name: string
}

export interface Session {
  status: 'loading' | 'anonymous' | 'authenticated'
  user?: SessionUser
  /** The session ended by itself, not because the person left. */
  expired: boolean
  /** The last login attempt failed. */
  loginFailed: boolean
  /** Path requested before the login. Always internal. */
  returnTo: string
  /** Leaves the page to the provider's login and comes back to the given path. */
  login: (returnTo?: string) => void
  /** Ends the session here, in the other tabs and in the provider. */
  logout: () => void
}

export const SessionContext = createContext<Session | undefined>(undefined)

export function useSession(): Session {
  const session = use(SessionContext)
  if (!session) {
    throw new Error('useSession must be used inside SessionProvider')
  }
  return session
}
