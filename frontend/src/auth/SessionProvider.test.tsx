import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { StrictMode } from 'react'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { beforeEach, expect, it, vi } from 'vitest'

import { createTestUser } from '../test/render'
import { CallbackPage } from './CallbackPage'
import { RequireSession } from './RequireSession'
import { endLocalSession } from './session'
import { useSession } from './SessionContext'
import { SessionProvider } from './SessionProvider'
import { userManager } from './userManager'

// Replaces only the conversation with the provider: the tokens still go through the real store and events.
const signinSilent = vi.spyOn(userManager, 'signinSilent')
const signinCallback = vi.spyOn(userManager, 'signinCallback')
const signinRedirect = vi.spyOn(userManager, 'signinRedirect')
const signoutRedirect = vi.spyOn(userManager, 'signoutRedirect')

beforeEach(() => {
  signinSilent.mockRejectedValue(new Error('login_required'))
  signinCallback.mockRejectedValue(new Error('No matching state found in storage'))
  signinRedirect.mockResolvedValue()
  signoutRedirect.mockResolvedValue()
})

async function signIn(user = createTestUser()) {
  await userManager.storeUser(user)
  await userManager.events.load(user)
  return user
}

function Private() {
  const { user, logout } = useSession()
  return (
    <>
      <p>Olá, {user?.name}</p>
      <button onClick={logout}>Sair</button>
    </>
  )
}

function renderApp(address: string) {
  window.history.replaceState(null, '', `/app${address}`)
  const router = createMemoryRouter(
    [
      { element: <RequireSession />, children: [{ path: '/', element: <Private /> }, { path: '/profile', element: <Private /> }] },
      { path: '/auth/callback', element: <CallbackPage /> },
    ],
    { initialEntries: [address] },
  )
  render(
    <StrictMode>
      <SessionProvider>
        <RouterProvider router={router} />
      </SessionProvider>
    </StrictMode>,
  )
  return router
}

it('should restore the session from the provider after a reload', async () => {
  signinSilent.mockImplementation(() => signIn())

  renderApp('/profile')

  expect(screen.getByRole('status')).toBeInTheDocument()
  expect(await screen.findByText('Olá, Ana Souza')).toBeInTheDocument()
  expect(signinSilent).toHaveBeenCalledOnce()
  expect(signinRedirect).not.toHaveBeenCalled()
})

it('should show the login once, without redirecting, when the provider has no session', async () => {
  renderApp('/profile?tab=1')

  await userEvent.click(await screen.findByRole('button', { name: 'Entrar' }))

  expect(signinSilent).toHaveBeenCalledOnce()
  expect(signinRedirect).toHaveBeenCalledExactlyOnceWith({ state: { returnTo: '/profile?tab=1' } })
  expect(screen.queryByRole('alert')).not.toBeInTheDocument()
})

it('should process the login answer once and go back to the requested page', async () => {
  signinCallback.mockImplementation(() => signIn(createTestUser({ userState: { returnTo: '/profile' } })))

  const router = renderApp('/auth/callback?code=abc&state=xyz')

  expect(await screen.findByText('Olá, Ana Souza')).toBeInTheDocument()
  expect(router.state.location.pathname).toBe('/profile')
  expect(signinCallback).toHaveBeenCalledOnce()
  expect(signinSilent).not.toHaveBeenCalled()
})

it('should not leave the application after the login', async () => {
  signinCallback.mockImplementation(() => signIn(createTestUser({ userState: { returnTo: '//evil.example' } })))

  const router = renderApp('/auth/callback?code=abc&state=xyz')

  expect(await screen.findByText('Olá, Ana Souza')).toBeInTheDocument()
  expect(router.state.location.pathname).toBe('/')
})

it('should offer the login again when the login answer is invalid', async () => {
  renderApp('/auth/callback?error=access_denied&state=xyz')

  expect(await screen.findByRole('alert')).toHaveTextContent('Não foi possível entrar')
  expect(screen.getByRole('button', { name: 'Entrar' })).toBeEnabled()
})

it('should ignore a login answer outside the callback address', async () => {
  renderApp('/?code=abc&state=xyz')

  expect(await screen.findByRole('button', { name: 'Entrar' })).toBeInTheDocument()
  expect(signinCallback).not.toHaveBeenCalled()
})

it('should tell that the session ended by itself', async () => {
  signinSilent.mockImplementation(() => signIn())
  renderApp('/')
  await screen.findByText('Olá, Ana Souza')

  await endLocalSession()

  expect(await screen.findByRole('alert')).toHaveTextContent('Sua sessão terminou')
  expect(signinSilent).toHaveBeenCalledOnce()
})

it('should log out in the provider', async () => {
  signinSilent.mockImplementation(() => signIn())
  signoutRedirect.mockImplementation(() => userManager.removeUser())
  renderApp('/')

  await userEvent.click(await screen.findByRole('button', { name: 'Sair' }))

  expect(await screen.findByRole('button', { name: 'Entrar' })).toBeInTheDocument()
  expect(signoutRedirect).toHaveBeenCalledOnce()
  expect(screen.queryByRole('alert')).not.toBeInTheDocument()
})

it('should keep the tokens out of the browser storage', async () => {
  signinSilent.mockImplementation(() => signIn())
  renderApp('/')
  await screen.findByText('Olá, Ana Souza')

  await waitFor(async () => expect((await userManager.getUser())?.access_token).toBe('test-token'))
  expect(JSON.stringify({ ...localStorage, ...sessionStorage })).not.toContain('test-')
})
