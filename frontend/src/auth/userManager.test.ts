import { expect, it, vi } from 'vitest'

import { userManager } from './userManager'

it('should start the login with PKCE and keep the verifier only until the answer', async () => {
  // Arrange
  const authority = 'http://localhost:8180/realms/shortener'
  vi.stubGlobal('fetch', () =>
    Promise.resolve(Response.json({ issuer: authority, authorization_endpoint: `${authority}/auth` })),
  )
  let address = ''
  // jsdom does not navigate, so the redirect is read where the library would do it.
  const navigate = ({ url }: { url: string }) => {
    address = url
    return Promise.resolve({ url })
  }
  const navigator = { prepare: () => Promise.resolve({ navigate, close: () => undefined }) }
  Object.assign(userManager, { _redirectNavigator: navigator })

  // Act
  await userManager.signinRedirect({ state: { returnTo: '/profile' } })

  // Assert
  const parameters = Object.fromEntries(new URL(address).searchParams)
  expect(parameters).toMatchObject({
    client_id: 'shortener-frontend',
    response_type: 'code',
    redirect_uri: 'http://localhost:5173/app/auth/callback',
    code_challenge_method: 'S256',
  })
  expect(parameters.scope?.split(' ')).toContain('openid')
  expect(sessionStorage).toHaveLength(1)
  expect(localStorage).toHaveLength(0)
})
