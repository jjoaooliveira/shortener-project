import { screen, waitFor } from '@testing-library/react'
import { describe, expect, it } from 'vitest'

import { customerQueryOptions } from '../../api/customer'
import { AppLayout } from '../../layout/AppLayout'
import { json, problem, rateLimited, stubApi } from '../../test/api'
import { renderRoutes, renderWithProviders, testCustomer } from '../../test/render'
import { ProfilePage } from './ProfilePage'

const getMe = 'GET /api/customers/me'
const patchMe = 'PATCH /api/customers/me'

const nameField = () => screen.findByRole('textbox', { name: 'Nome' })
const saveButton = () => screen.getByRole('button', { name: 'Salvar nome' })
const patches = (requests: Request[]) => requests.filter((request) => request.method === 'PATCH')

describe('ProfilePage', () => {
  it('should show the name and the e-mail, which cannot be edited', async () => {
    stubApi({ [getMe]: () => json(testCustomer) })

    renderWithProviders(<ProfilePage />)

    expect(screen.getByRole('status')).toHaveTextContent('Carregando seu perfil…')
    expect(await nameField()).toHaveValue('Ana Souza')
    expect(screen.getByText('ana@example.com')).toBeInTheDocument()
    expect(screen.getAllByRole('textbox')).toHaveLength(1)
    expect(saveButton()).toBeDisabled()
  })

  it('should show the loading error and try again', async () => {
    let fail = true
    stubApi({ [getMe]: () => (fail ? new Response(null, { status: 403 }) : json(testCustomer)) })
    const { person } = renderWithProviders(<ProfilePage />)

    expect(await screen.findByRole('alert')).toHaveTextContent('Você não tem permissão')
    fail = false
    await person.click(screen.getByRole('button', { name: 'Tentar de novo' }))

    expect(await nameField()).toHaveValue('Ana Souza')
    expect(screen.getByRole('heading', { name: 'Perfil' })).toHaveFocus()
  })

  it('should keep the notice and the focus while trying again, until there is an answer', async () => {
    let answer: (response: Response) => void = () => {}
    let first = true
    stubApi({
      [getMe]: () => {
        if (first) {
          first = false
          return new Response(null, { status: 403 })
        }
        return new Promise<Response>((resolve) => (answer = resolve))
      },
    })
    const { person } = renderWithProviders(<ProfilePage />)
    const retry = await screen.findByRole('button', { name: 'Tentar de novo' })

    await person.click(retry)

    await waitFor(() => expect(retry).toHaveAttribute('aria-busy', 'true'))
    expect(retry).toHaveFocus()
    expect(screen.getByRole('alert')).toHaveTextContent('Você não tem permissão')
    expect(screen.queryByRole('status')).not.toBeInTheDocument()

    answer(new Response(null, { status: 403 }))
    await waitFor(() => expect(retry).not.toHaveAttribute('aria-busy'))
    expect(retry).toHaveFocus()
  })

  it('should explain a profile that cannot be created from the account', async () => {
    stubApi({ [getMe]: () => problem(400, 'Token has no email claim') })

    renderWithProviders(<ProfilePage />)

    expect(await screen.findByRole('alert')).toHaveTextContent('Confira se ela tem um e-mail cadastrado')
    expect(screen.getByRole('button', { name: 'Tentar de novo' })).toBeEnabled()
  })

  it('should save only the name, update the header and confirm', async () => {
    const requests = stubApi({
      [getMe]: () => json(testCustomer),
      [patchMe]: () => json({ ...testCustomer, name: 'Ana Lima' }),
    })
    const { person, queryClient } = renderRoutes(
      [{ element: <AppLayout />, children: [{ path: '/profile', element: <ProfilePage /> }] }],
      { route: '/profile' },
    )

    const field = await nameField()
    await person.clear(field)
    await person.type(field, '  Ana Lima  ')
    await person.click(saveButton())

    expect(await screen.findByText('Nome atualizado.')).toBeInTheDocument()
    await expect(patches(requests)[0]?.json()).resolves.toEqual({ name: 'Ana Lima' })
    expect(queryClient.getQueryData(customerQueryOptions.queryKey)?.name).toBe('Ana Lima')
    expect(await screen.findByText('Ana Lima', { selector: 'header span' })).toBeInTheDocument()
    expect(field).toHaveValue('Ana Lima')
    expect(field).toHaveFocus()
    expect(saveButton()).toBeDisabled()
  })

  it('should not send a name that did not change', async () => {
    const requests = stubApi({ [getMe]: () => json(testCustomer) })
    const { person } = renderWithProviders(<ProfilePage />)
    const field = await nameField()

    await person.type(field, ' {Enter}')

    expect(saveButton()).toBeDisabled()
    expect(patches(requests)).toHaveLength(0)
  })

  it.each([
    ['   ', 'Informe seu nome.'],
    ['a'.repeat(256), 'O nome pode ter no máximo 255 caracteres.'],
  ])('should reject the invalid name %j without a request', async (value, message) => {
    const requests = stubApi({ [getMe]: () => json(testCustomer) })
    const { person } = renderWithProviders(<ProfilePage />)
    const field = await nameField()

    await person.clear(field)
    await person.click(field)
    await person.paste(value)
    await person.click(saveButton())

    expect(field).toHaveAccessibleDescription(message)
    expect(field).toBeInvalid()
    expect(patches(requests)).toHaveLength(0)
  })

  it('should show a rejection of the API next to the field until it is edited', async () => {
    stubApi({ [getMe]: () => json(testCustomer), [patchMe]: () => problem(400, 'Name value is null or blank') })
    const { person } = renderWithProviders(<ProfilePage />)
    const field = await nameField()

    await person.type(field, ' Lima{Enter}')

    await waitFor(() => expect(field).toHaveAccessibleDescription(/O servidor recusou este nome/))
    expect(field).toHaveValue('Ana Souza Lima')
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()

    await person.type(field, 's')
    await waitFor(() => expect(field).not.toHaveAccessibleDescription())
  })

  it('should show the wait after too many requests, keeping what was typed', async () => {
    stubApi({ [getMe]: () => json(testCustomer), [patchMe]: () => rateLimited(30) })
    const { person } = renderWithProviders(<ProfilePage />)
    const field = await nameField()

    await person.type(field, ' Lima{Enter}')

    expect(await screen.findByRole('alert')).toHaveTextContent('Aguarde 30 segundos')
    expect(field).toHaveValue('Ana Souza Lima')
  })

  it('should not send twice while saving', async () => {
    let answer: (response: Response) => void = () => {}
    const requests = stubApi({
      [getMe]: () => json(testCustomer),
      [patchMe]: () => new Promise<Response>((resolve) => (answer = resolve)),
    })
    const { person } = renderWithProviders(<ProfilePage />)
    const field = await nameField()
    await person.type(field, ' Lima')

    await person.click(saveButton())
    await waitFor(() => expect(saveButton()).toHaveAttribute('aria-busy', 'true'))
    await person.click(saveButton())
    await person.type(field, '{Enter}')

    expect(field).toHaveAttribute('readonly')
    expect(patches(requests)).toHaveLength(1)
    answer(json({ ...testCustomer, name: 'Ana Souza Lima' }))
    expect(await screen.findByText('Nome atualizado.')).toBeInTheDocument()
  })

  it('should keep what is being typed when the profile is loaded again', async () => {
    let stored = testCustomer
    stubApi({ [getMe]: () => json(stored) })
    const { person, queryClient } = renderWithProviders(<ProfilePage />)
    const field = await nameField()
    await person.type(field, ' Lima')

    stored = { ...testCustomer, name: 'Outro Nome', email: 'novo@example.com' }
    await queryClient.refetchQueries({ queryKey: customerQueryOptions.queryKey })

    expect(await screen.findByText('novo@example.com')).toBeInTheDocument()
    expect(field).toHaveValue('Ana Souza Lima')
  })
})
