import './index.css'

import { QueryClientProvider } from '@tanstack/react-query'
import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { createBrowserRouter } from 'react-router'
import { RouterProvider } from 'react-router/dom'

import { clearCacheWhenUserChanges, createQueryClient } from './api/queryClient'
import { SessionProvider } from './auth/SessionProvider'
import { userManager } from './auth/userManager'
import { ToastProvider } from './components/ToastProvider'
import { routes } from './routes'

const queryClient = createQueryClient()
clearCacheWhenUserChanges(queryClient, userManager)

// With the trailing slash, so that the home page stays at /app/, where the server answers.
const router = createBrowserRouter(routes, { basename: import.meta.env.BASE_URL })

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <QueryClientProvider client={queryClient}>
      <SessionProvider>
        <ToastProvider>
          <RouterProvider router={router} />
        </ToastProvider>
      </SessionProvider>
    </QueryClientProvider>
  </StrictMode>,
)
