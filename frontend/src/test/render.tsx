import { type QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, type RenderResult } from '@testing-library/react'
import userEvent, { type UserEvent } from '@testing-library/user-event'
import { User } from 'oidc-client-ts'
import type { ReactElement } from 'react'
import { createMemoryRouter, type RouteObject, RouterProvider } from 'react-router'
import { vi } from 'vitest'

import type { Customer } from '../api/client'
import { createQueryClient } from '../api/queryClient'
import { type Session, SessionContext } from '../auth/SessionContext'
import { userManager } from '../auth/userManager'
import { ToastProvider } from '../components/ToastProvider'

export const testCustomer: Customer = {
  username: '7d0f7a0e-4c38-4f0b-9a55-0c1f6f3f2a11',
  name: 'Ana Souza',
  email: 'ana@example.com',
  _links: { self: { href: 'http://localhost:8080/api/customers/me' } },
}

export function createTestUser(overrides: Partial<ConstructorParameters<typeof User>[0]> = {}): User {
  return new User({
    access_token: 'test-token',
    refresh_token: 'test-refresh-token',
    token_type: 'Bearer',
    expires_at: Math.floor(Date.now() / 1000) + 300,
    profile: {
      sub: testCustomer.username,
      name: testCustomer.name,
      email: testCustomer.email,
      iss: 'http://localhost:8180/realms/shortener',
      aud: 'shortener-frontend',
      exp: 0,
      iat: 0,
    },
    ...overrides,
  })
}

interface RenderOptions {
  /** Initial address, relative to /app. */
  route?: string
  /** Replaces parts of the session. The default is an authenticated person whose token is "test-token". */
  session?: Partial<Session>
}

interface Rendered extends RenderResult {
  /** Simulates the person's clicks and typing. */
  person: UserEvent
  queryClient: QueryClient
  session: Session
  router: ReturnType<typeof createMemoryRouter>
}

/** Renders an element inside the providers the application has. Combine with {@link stubApi} from ./api. */
export function renderWithProviders(ui: ReactElement, options?: RenderOptions): Rendered {
  return renderRoutes([{ path: '*', element: ui }], options)
}

export function renderRoutes(routes: RouteObject[], { route = '/', session: changes }: RenderOptions = {}): Rendered {
  const session: Session = {
    status: 'authenticated',
    user: { id: testCustomer.username, name: testCustomer.name },
    expired: false,
    loginFailed: false,
    returnTo: '/',
    login: vi.fn(),
    logout: vi.fn(),
    ...changes,
  }
  if (session.status === 'authenticated') {
    // The HTTP client reads the token from here.
    void userManager.storeUser(createTestUser())
  }

  const queryClient = createQueryClient()
  // Same rule as the application for what to retry, without the wait between attempts.
  queryClient.setDefaultOptions({
    ...queryClient.getDefaultOptions(),
    queries: { ...queryClient.getDefaultOptions().queries, retryDelay: 0 },
  })
  const router = createMemoryRouter(routes, { initialEntries: [route] })

  const result = render(
    <QueryClientProvider client={queryClient}>
      <SessionContext value={session}>
        <ToastProvider>
          <RouterProvider router={router} />
        </ToastProvider>
      </SessionContext>
    </QueryClientProvider>,
  )
  return { ...result, person: userEvent.setup(), queryClient, session, router }
}
