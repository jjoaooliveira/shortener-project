import { Navigate } from 'react-router'

import { LoadingIndicator } from '../components/LoadingIndicator'
import { LoginPage } from './LoginPage'
import { useSession } from './SessionContext'

/** The provider returns here. SessionProvider exchanges the code; this page only decides where to go next. */
export function CallbackPage() {
  const { status, returnTo, loginFailed } = useSession()

  if (status === 'loading') {
    return <LoadingIndicator fullPage label="Entrando…" />
  }
  if (loginFailed && status === 'anonymous') {
    return <LoginPage />
  }
  return <Navigate to={returnTo} replace />
}
