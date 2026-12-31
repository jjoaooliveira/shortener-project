import { Outlet, useLocation } from 'react-router'

import { LoadingIndicator } from '../components/LoadingIndicator'
import { LoginPage } from './LoginPage'
import { useSession } from './SessionContext'

/** Shows the login in place of the protected routes, keeping the requested address. */
export function RequireSession() {
  const { status } = useSession()
  const location = useLocation()

  if (status === 'loading') {
    return <LoadingIndicator fullPage />
  }
  if (status === 'anonymous') {
    return <LoginPage returnTo={location.pathname + location.search + location.hash} />
  }
  return <Outlet />
}
