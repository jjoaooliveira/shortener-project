import type { RouteObject } from 'react-router'

import { CallbackPage } from './auth/CallbackPage'
import { RequireSession } from './auth/RequireSession'
import { signinCallbackPath } from './config'
import { LinksPage } from './features/links/LinksPage'
import { ProfilePage } from './features/profile/ProfilePage'
import { StatisticsPage } from './features/statistics/StatisticsPage'
import { AppLayout } from './layout/AppLayout'
import { NotFoundPage } from './pages/NotFoundPage'
import { UnexpectedErrorPage } from './pages/UnexpectedErrorPage'

/** Relative to /app, the router's basename. */
export const routes: RouteObject[] = [
  {
    errorElement: <UnexpectedErrorPage />,
    children: [
      {
        element: <RequireSession />,
        children: [
          {
            element: <AppLayout />,
            children: [
              { path: '/', element: <LinksPage /> },
              { path: '/links/:id/statistics', element: <StatisticsPage /> },
              { path: '/profile', element: <ProfilePage /> },
            ],
          },
        ],
      },
      { path: signinCallbackPath, element: <CallbackPage /> },
      { path: '*', element: <NotFoundPage /> },
    ],
  },
]
