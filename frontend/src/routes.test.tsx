import { screen } from '@testing-library/react'
import { expect, it } from 'vitest'

import { routes } from './routes'
import { json, stubApi } from './test/api'
import { renderRoutes, testCustomer } from './test/render'

it('should show the current name, the navigation and the logout around the pages', async () => {
  stubApi({ 'GET /api/customers/me': () => json({ ...testCustomer, name: 'Ana Lima' }) })
  const { person, session } = renderRoutes(routes)

  expect(await screen.findByText('Ana Lima')).toBeInTheDocument()
  expect(screen.getByRole('heading', { name: 'Seus links' })).toBeInTheDocument()

  await person.click(screen.getByRole('link', { name: 'Perfil' }))
  expect(screen.getByRole('heading', { name: 'Perfil' })).toBeInTheDocument()
  expect(screen.getByRole('link', { name: 'Perfil' })).toHaveAttribute('aria-current', 'page')

  await person.click(screen.getByRole('button', { name: 'Sair' }))
  expect(session.logout).toHaveBeenCalledOnce()
})

it('should show the name of the token when the API fails', async () => {
  stubApi({ 'GET /api/customers/me': () => new Response(null, { status: 403 }) })

  renderRoutes(routes)

  expect(await screen.findByText('Ana Souza')).toBeInTheDocument()
})

it('should ask for the login before a protected page, keeping its address', async () => {
  const { person, session } = renderRoutes(routes, { route: '/profile', session: { status: 'anonymous' } })

  await person.click(screen.getByRole('button', { name: 'Entrar' }))

  expect(screen.queryByRole('heading', { name: 'Perfil' })).not.toBeInTheDocument()
  expect(session.login).toHaveBeenCalledExactlyOnceWith('/profile')
})

it('should show the page for unknown addresses without asking for the login', () => {
  renderRoutes(routes, { route: '/nothing/here', session: { status: 'anonymous' } })

  expect(screen.getByRole('heading', { name: 'Página não encontrada' })).toBeInTheDocument()
})
