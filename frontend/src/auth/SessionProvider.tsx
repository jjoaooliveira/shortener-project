import type { User } from 'oidc-client-ts'
import { type ReactNode, useEffect, useMemo, useRef, useState } from 'react'
import { AuthProvider, useAuth } from 'react-oidc-context'

import { basePath, signinCallbackPath } from '../config'
import { type LogoutChannel, openLogoutChannel } from './logoutChannel'
import { safeReturnTo } from './returnTo'
import { endLocalSession, renewBeforeExpiration, renewSession } from './session'
import { type Session, SessionContext, type SessionUser } from './SessionContext'
import { userManager } from './userManager'

export function SessionProvider({ children }: { children: ReactNode }) {
  const [isCallback] = useState(() => window.location.pathname === basePath + signinCallbackPath)

  return (
    <AuthProvider userManager={userManager} skipSigninCallback={!isCallback}>
      <SessionState>{children}</SessionState>
    </AuthProvider>
  )
}

function SessionState({ children }: { children: ReactNode }) {
  const auth = useAuth()
  const { isLoading, user } = auth
  const [restoring, setRestoring] = useState(true)
  const [expired, setExpired] = useState(false)
  // The person asked to leave, here or in another tab.
  const leaving = useRef(false)
  const logoutChannel = useRef<LogoutChannel>(undefined)

  // The tokens live in memory, so a reload loses them. The provider may still have a session: it is asked once, in a
  // hidden iframe, and a refusal leads to the login screen instead of a redirect. The same goes for a login answer that
  // this tab cannot use: the link of the verification e-mail opens another tab, which does not have the state of the
  // login, and the first one gets "authentication_expired". In both, the provider already has a session.
  useEffect(() => {
    if (!restoring || isLoading) {
      return
    }
    const attempt = user ? Promise.resolve(user) : renewSession()
    void attempt.catch(() => undefined).finally(() => setRestoring(false))
  }, [restoring, isLoading, user])

  useEffect(() => {
    const removeUnloaded = userManager.events.addUserUnloaded(() => setExpired(!leaving.current))
    const removeLoaded = userManager.events.addUserLoaded(() => setExpired(false))
    return () => {
      removeUnloaded()
      removeLoaded()
    }
  }, [])

  useEffect(() => renewBeforeExpiration(), [])

  useEffect(() => {
    const channel = openLogoutChannel(() => {
      leaving.current = true
      void endLocalSession().finally(() => {
        leaving.current = false
      })
    })
    logoutChannel.current = channel
    return () => channel.close()
  }, [])

  const session = useMemo<Session>(
    () => ({
      status: isLoading || (restoring && !user) ? 'loading' : user ? 'authenticated' : 'anonymous',
      user: user ? toSessionUser(user) : undefined,
      expired,
      loginFailed: auth.error?.source === 'signinCallback' || auth.error?.source === 'signinRedirect',
      returnTo: safeReturnTo((user?.state as { returnTo?: unknown } | undefined)?.returnTo),
      login: (returnTo = '/') => {
        void auth.signinRedirect({ state: { returnTo: safeReturnTo(returnTo) } })
      },
      logout: () => {
        leaving.current = true
        void (async () => {
          // First, while there is still a user to announce.
          await logoutChannel.current?.announce()
          await auth.signoutRedirect()
        })().finally(() => {
          leaving.current = false
        })
      },
    }),
    [auth, isLoading, restoring, user, expired],
  )

  return <SessionContext value={session}>{children}</SessionContext>
}

function toSessionUser({ profile }: User): SessionUser {
  return { id: profile.sub, name: profile.name || profile.preferred_username || profile.email || 'Minha conta' }
}
