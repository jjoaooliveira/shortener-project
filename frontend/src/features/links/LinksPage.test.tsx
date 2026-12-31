import { screen, waitFor, within } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'

import type { ShortLink } from '../../api/client'
import { json, problem, rateLimited, stubApi } from '../../test/api'
import { renderRoutes } from '../../test/render'
import { LinksPage } from './LinksPage'

const LIST = 'GET /api/customers/me/resources'

function shortLink(id: number, address = `https://example.com/page-${id}`): ShortLink {
  return {
    id,
    code: `code${id}`,
    address,
    createdAt: '2026-03-15T12:00:00Z',
    _links: {
      self: { href: `http://api.internal/api/resources/${id}` },
      short: { href: `http://sho.rt/code${id}` },
    },
  }
}

/** A tiny in-memory version of the API, with pages of `size` links. */
function stubLinks(initial: ShortLink[], size = 10, overrides: Parameters<typeof stubApi>[0] = {}) {
  const links = [...initial]
  const handlers: Parameters<typeof stubApi>[0] = {
    [LIST]: (request) => {
      const number = Number(new URL(request.url).searchParams.get('page'))
      const content = links.slice(number * size, (number + 1) * size)
      return json({
        ...(content.length > 0 && { _embedded: { resourceDTOList: content } }),
        _links: {},
        page: { number, size, totalElements: links.length, totalPages: Math.ceil(links.length / size) },
      })
    },
    'POST /api/resources': async (request) => {
      const { address } = (await request.json()) as { address: string }
      const link = shortLink(99, address)
      links.unshift(link)
      return json(link, { status: 201 })
    },
  }
  for (const link of initial) {
    handlers[`PATCH /api/resources/${link.id}`] = async (request) => {
      const { address } = (await request.json()) as { address: string }
      const saved = { ...link, address }
      links.splice(
        links.findIndex(({ id }) => id === link.id),
        1,
        saved,
      )
      return json(saved)
    }
    handlers[`DELETE /api/resources/${link.id}`] = () => {
      links.splice(
        links.findIndex(({ id }) => id === link.id),
        1,
      )
      return new Response(null, { status: 204 })
    }
  }
  return stubApi({ ...handlers, ...overrides })
}

function renderPage(route = '/') {
  return renderRoutes([{ path: '/', element: <LinksPage /> }], { route })
}

const button = (name: string) => screen.getByRole('button', { name })
const destination = () => screen.getByRole('textbox', { name: 'Endereço de destino' })
const writes = (requests: Request[]) => requests.filter(({ method }) => method !== 'GET')
const originalClipboard = () => Object.getOwnPropertyDescriptor(navigator, 'clipboard')

afterEach(() => {
  vi.restoreAllMocks()
})

describe('list', () => {
  it('should show the newest links first, with the date and safe external links', async () => {
    const requests = stubLinks([shortLink(1)])
    renderPage()

    const link = await screen.findByRole('link', { name: 'http://sho.rt/code1' })
    expect(link).toHaveAttribute('rel', 'noopener noreferrer')
    expect(screen.getByRole('link', { name: 'https://example.com/page-1' })).toBeInTheDocument()
    expect(screen.getByText(/15\/03\/2026/)).toBeInTheDocument()
    const query = new URL(requests[0]!.url).searchParams
    expect(query.get('sort')).toBe('createdAt,desc')
    expect(query.get('page')).toBe('0')
  })

  it('should not make a javascript destination clickable', async () => {
    stubLinks([shortLink(1, 'javascript:alert(1)')])
    renderPage()

    expect(await screen.findByText('javascript:alert(1)')).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'javascript:alert(1)' })).not.toBeInTheDocument()
  })

  it('should show the empty state', async () => {
    stubLinks([])
    renderPage()

    expect(await screen.findByRole('heading', { name: 'Nenhum link ainda' })).toBeInTheDocument()
  })

  it('should show the error and try again', async () => {
    let fail = true
    stubApi({
      [LIST]: () =>
        fail
          ? problem(403, 'No access')
          : json({ _links: {}, page: { number: 0, size: 10, totalElements: 0, totalPages: 0 } }),
    })
    const { person } = renderPage()
    expect(await screen.findByRole('alert')).toHaveTextContent('Você não tem permissão para fazer isso.')

    fail = false
    await person.click(button('Tentar de novo'))

    expect(await screen.findByRole('heading', { name: 'Nenhum link ainda' })).toBeInTheDocument()
  })

  it('should keep the notice and the focus while trying again, and then focus the list', async () => {
    let answer: (response: Response) => void = () => {}
    let first = true
    stubApi({
      [LIST]: () => {
        if (first) {
          first = false
          return problem(403, 'No access')
        }
        return new Promise<Response>((resolve) => (answer = resolve))
      },
    })
    const { person } = renderPage()
    const retry = await screen.findByRole('button', { name: 'Tentar de novo' })

    await person.click(retry)

    await waitFor(() => expect(retry).toHaveAttribute('aria-busy', 'true'))
    expect(retry).toHaveFocus()
    expect(screen.getByRole('alert')).toBeInTheDocument()
    expect(screen.queryByText('Carregando seus links…')).not.toBeInTheDocument()

    answer(json({ _links: {}, page: { number: 0, size: 10, totalElements: 0, totalPages: 0 } }))
    expect(await screen.findByRole('heading', { name: 'Nenhum link ainda' })).toBeInTheDocument()
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Links criados' })).toHaveFocus()
  })

  it('should not take the focus from the form when trying again works', async () => {
    let answer: (response: Response) => void = () => {}
    let first = true
    stubApi({
      [LIST]: () => {
        if (first) {
          first = false
          return problem(403, 'No access')
        }
        return new Promise<Response>((resolve) => (answer = resolve))
      },
    })
    const { person } = renderPage()
    await person.click(await screen.findByRole('button', { name: 'Tentar de novo' }))
    await person.type(destination(), 'https://')

    answer(json({ _links: {}, page: { number: 0, size: 10, totalElements: 0, totalPages: 0 } }))

    expect(await screen.findByRole('heading', { name: 'Nenhum link ainda' })).toBeInTheDocument()
    expect(destination()).toHaveFocus()
  })
})

describe('pagination', () => {
  const three = [shortLink(1), shortLink(2), shortLink(3)]

  it('should move between pages and keep the page in the address', async () => {
    stubLinks(three, 2)
    const { person, router } = renderPage()
    const nav = await screen.findByRole('navigation', { name: 'Paginação' })
    expect(within(nav).getByRole('link', { name: 'Página anterior' })).toHaveAttribute('aria-disabled', 'true')

    await person.click(within(nav).getByRole('link', { name: 'Próxima página' }))

    expect(await screen.findByRole('link', { name: 'http://sho.rt/code3' })).toBeInTheDocument()
    expect(router.state.location.search).toBe('?page=2')
    expect(screen.getByText('Página 2 de 2')).toBeInTheDocument()
  })

  it.each(['0', 'abc', '-1', '1.5'])('should treat page=%s as the first page', async (value) => {
    const requests = stubLinks(three, 2)
    renderPage(`/?page=${value}`)

    await screen.findByRole('link', { name: 'http://sho.rt/code1' })
    expect(new URL(requests[0]!.url).searchParams.get('page')).toBe('0')
  })

  it('should go to the last page when asked for one past the end', async () => {
    const requests = stubLinks(three, 2)
    const { router } = renderPage('/?page=9')

    expect(await screen.findByRole('link', { name: 'http://sho.rt/code3' })).toBeInTheDocument()
    expect(router.state.location.search).toBe('?page=2')
    expect(requests).toHaveLength(2)
  })

  it('should go back a page after deleting its only link', async () => {
    stubLinks(three, 2)
    const { person, router } = renderPage('/?page=2')

    await person.click(await screen.findByRole('button', { name: 'Excluir link code3' }))
    await person.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Excluir' }))

    expect(await screen.findByRole('link', { name: 'http://sho.rt/code1' })).toBeInTheDocument()
    expect(router.state.location.search).toBe('')
  })
})

describe('creation', () => {
  it('should create, highlight the new link and refresh the list', async () => {
    const requests = stubLinks([])
    const { person } = renderPage()
    await screen.findByRole('heading', { name: 'Nenhum link ainda' })

    await person.type(destination(), 'https://example.com/new')
    await person.click(button('Criar link'))

    const highlight = await screen.findByRole('region', { name: 'Link criado' })
    expect(within(highlight).getByRole('link', { name: 'http://sho.rt/code99' })).toBeInTheDocument()
    expect(within(highlight).getByRole('button', { name: 'Copiar novo link' })).toBeInTheDocument()
    expect(await screen.findByRole('button', { name: 'Editar link code99' })).toBeInTheDocument()
    expect(destination()).toHaveValue('')
    expect(writes(requests)).toHaveLength(1)
  })

  it.each(['', 'example.com', 'ftp://example.com', `https://example.com/${'a'.repeat(250)}`])(
    'should not send the invalid address "%s"',
    async (value) => {
      const requests = stubLinks([])
      const { person } = renderPage()

      if (value) {
        await person.type(destination(), value)
      }
      await person.click(button('Criar link'))

      expect(destination()).toBeInvalid()
      expect(writes(requests)).toHaveLength(0)
    },
  )

  it('should not send twice while the first request is running', async () => {
    let answer: (response: Response) => void = () => {}
    const requests = stubLinks([], 10, {
      'POST /api/resources': () => new Promise<Response>((resolve) => (answer = resolve)),
    })
    const { person } = renderPage()

    await person.type(destination(), 'https://example.com{Enter}{Enter}')
    await person.click(button('Criar link'))

    expect(writes(requests)).toHaveLength(1)
    answer(json(shortLink(99), { status: 201 }))
  })

  it('should show a refusal of the server next to the field', async () => {
    stubLinks([], 10, { 'POST /api/resources': () => problem(400, 'Address value is not valid') })
    const { person } = renderPage()

    await person.type(destination(), 'https://exa_mple.com')
    await person.click(button('Criar link'))

    await waitFor(() => expect(destination()).toBeInvalid())
    expect(destination()).toHaveAccessibleDescription(/O servidor recusou este endereço/)
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it('should explain in Portuguese that no code was available, keeping the address', async () => {
    stubLinks([], 10, { 'POST /api/resources': () => problem(503, 'Could not generate a unique short code') })
    const { person } = renderPage()

    await person.type(destination(), 'https://example.com')
    await person.click(button('Criar link'))

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'O servidor não conseguiu concluir a operação. Tente de novo em instantes.',
    )
    expect(destination()).toHaveValue('https://example.com')
  })

  it('should show the rate limit in a notice', async () => {
    stubLinks([], 10, { 'POST /api/resources': () => rateLimited(30) })
    const { person } = renderPage()

    await person.type(destination(), 'https://example.com')
    await person.click(button('Criar link'))

    expect(await screen.findByRole('alert')).toHaveTextContent('Aguarde 30 segundos')
    expect(destination()).not.toBeInvalid()
  })
})

describe('editing', () => {
  it('should change the destination', async () => {
    const requests = stubLinks([shortLink(1)])
    const { person } = renderPage()

    await person.click(await screen.findByRole('button', { name: 'Editar link code1' }))
    const field = screen.getByRole('textbox', { name: 'Novo endereço de destino' })
    expect(field).toHaveValue('https://example.com/page-1')
    await person.clear(field)
    await person.type(field, 'https://example.com/changed')
    await person.click(button('Salvar'))

    expect(await screen.findByRole('link', { name: 'https://example.com/changed' })).toBeInTheDocument()
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(screen.getByText('Destino atualizado.')).toBeInTheDocument()
    expect(writes(requests)).toHaveLength(1)
  })

  it('should close and refresh when the link no longer exists', async () => {
    const requests = stubLinks([shortLink(1)], 10, {
      'PATCH /api/resources/1': () => problem(404, 'Resource not found'),
    })
    const { person } = renderPage()

    await person.click(await screen.findByRole('button', { name: 'Editar link code1' }))
    await person.click(button('Salvar'))

    expect(await screen.findByText('Este link já não existe. A lista foi atualizada.')).toBeInTheDocument()
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(requests.filter(({ method }) => method === 'GET')).toHaveLength(2)
  })

  it('should stay open and show the wait after too many requests', async () => {
    const requests = stubLinks([shortLink(1)], 10, { 'PATCH /api/resources/1': () => rateLimited(30) })
    const { person } = renderPage()

    await person.click(await screen.findByRole('button', { name: 'Editar link code1' }))
    const dialog = screen.getByRole('dialog')
    await person.type(within(dialog).getByRole('textbox'), '/changed')
    await person.click(within(dialog).getByRole('button', { name: 'Salvar' }))

    expect(await within(dialog).findByRole('alert')).toHaveTextContent('Aguarde 30 segundos')
    expect(dialog).toHaveAttribute('open')
    expect(within(dialog).getByRole('textbox')).toHaveValue('https://example.com/page-1/changed')
    expect(writes(requests)).toHaveLength(1)
    expect(requests.filter(({ method }) => method === 'GET')).toHaveLength(1)
  })
})

describe('deletion', () => {
  it('should delete after confirmation and move the focus to the list', async () => {
    const requests = stubLinks([shortLink(1), shortLink(2)])
    const { person } = renderPage()

    await person.click(await screen.findByRole('button', { name: 'Excluir link code1' }))
    expect(button('Cancelar')).toHaveFocus()
    await person.click(button('Excluir'))

    expect(await screen.findByText('Link excluído.')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Excluir link code1' })).not.toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Links criados' })).toHaveFocus()
    expect(writes(requests)).toHaveLength(1)
  })

  it('should keep the link when cancelled', async () => {
    const requests = stubLinks([shortLink(1)])
    const { person } = renderPage()

    await person.click(await screen.findByRole('button', { name: 'Excluir link code1' }))
    await person.click(button('Cancelar'))

    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(button('Excluir link code1')).toBeInTheDocument()
    expect(writes(requests)).toHaveLength(0)
  })

  it('should say that the link no longer exists and refresh', async () => {
    const requests = stubLinks([shortLink(1)], 10, {
      'DELETE /api/resources/1': () => problem(404, 'Resource not found'),
    })
    const { person } = renderPage()

    await person.click(await screen.findByRole('button', { name: 'Excluir link code1' }))
    await person.click(button('Excluir'))

    expect(await screen.findByText('Este link já não existe. A lista foi atualizada.')).toBeInTheDocument()
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(requests.filter(({ method }) => method === 'GET')).toHaveLength(2)
  })

  it('should stay open and show the wait after too many requests', async () => {
    const requests = stubLinks([shortLink(1)], 10, { 'DELETE /api/resources/1': () => rateLimited(30) })
    const { person } = renderPage()

    await person.click(await screen.findByRole('button', { name: 'Excluir link code1' }))
    const dialog = screen.getByRole('dialog')
    await person.click(within(dialog).getByRole('button', { name: 'Excluir' }))

    expect(await within(dialog).findByRole('alert')).toHaveTextContent('Aguarde 30 segundos')
    expect(dialog).toHaveAttribute('open')
    expect(writes(requests)).toHaveLength(1)
    expect(requests.filter(({ method }) => method === 'GET')).toHaveLength(1)
  })
})

describe('copying', () => {
  it('should copy the short link', async () => {
    stubLinks([shortLink(1)])
    const { person } = renderPage()

    await person.click(await screen.findByRole('button', { name: 'Copiar link code1' }))

    expect(await screen.findByText('Link copiado.')).toBeInTheDocument()
    expect(await navigator.clipboard.readText()).toBe('http://sho.rt/code1')
  })

  it('should offer the text when the clipboard refuses', async () => {
    stubLinks([shortLink(1)])
    const { person } = renderPage()
    const copy = await screen.findByRole('button', { name: 'Copiar link code1' })
    vi.spyOn(navigator.clipboard, 'writeText').mockRejectedValue(new Error('denied'))

    await person.click(copy)

    expect(await screen.findByRole('textbox', { name: 'Link para copiar' })).toHaveValue('http://sho.rt/code1')
    expect(screen.queryByText('Link copiado.')).not.toBeInTheDocument()
  })

  it('should offer the text when there is no clipboard', async () => {
    stubLinks([shortLink(1)])
    const { person } = renderPage()
    const copy = await screen.findByRole('button', { name: 'Copiar link code1' })
    const original = originalClipboard()!
    Object.defineProperty(navigator, 'clipboard', { value: undefined, configurable: true })

    try {
      await person.click(copy)

      expect(await screen.findByRole('textbox', { name: 'Link para copiar' })).toHaveFocus()
    } finally {
      Object.defineProperty(navigator, 'clipboard', original)
    }
  })
})
