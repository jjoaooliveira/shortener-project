import { fireEvent, screen, waitFor, within } from '@testing-library/react'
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
    blocked: false,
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

  it.each(['', 'example.com', 'ftp://example.com', `https://example.com/${'a'.repeat(2029)}`, `https://a.com/${'ã'.repeat(340)}`])(
    'should not send the invalid address "%s"',
    async (value) => {
      const requests = stubLinks([])
      const { person } = renderPage()

      await person.click(destination())
      await person.paste(value)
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
    stubLinks([], 10, { 'POST /api/resources': () => problem(400, 'Address value is not valid', 'address') })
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

describe('options of a new link', () => {
  const alias = () => screen.getByRole('textbox', { name: 'Alias' })

  async function openOptions(overrides: Parameters<typeof stubApi>[0] = {}) {
    const requests = stubLinks([], 10, overrides)
    const rendered = renderPage()
    await rendered.person.type(destination(), 'https://example.com/a')
    await rendered.person.click(button('Mais opções'))
    return { ...rendered, requests }
  }

  it('should send only the address when there is nothing else', async () => {
    const { person, requests } = await openOptions()

    await person.click(button('Criar link'))

    await screen.findByRole('region', { name: 'Link criado' })
    expect(await writes(requests)[0]!.json()).toEqual({ address: 'https://example.com/a' })
  })

  it('should send the alias, the title and the expiration in UTC', async () => {
    const { person, requests } = await openOptions()

    await person.type(alias(), ' promo ')
    await person.type(screen.getByRole('textbox', { name: 'Título' }), 'Campanha')
    fireEvent.change(screen.getByLabelText('Expira em'), { target: { value: '2999-01-02T03:04' } })
    await person.click(button('Criar link'))

    await screen.findByRole('region', { name: 'Link criado' })
    expect(await writes(requests)[0]!.json()).toEqual({
      address: 'https://example.com/a',
      alias: 'promo',
      title: 'Campanha',
      expiresAt: new Date(2999, 0, 2, 3, 4).toISOString(),
    })
    expect(screen.queryByRole('textbox', { name: 'Alias' })).not.toBeInTheDocument()
  })

  it('should focus the first field with a problem, without sending', async () => {
    const { person, requests } = await openOptions()

    await person.type(alias(), 'a b')
    fireEvent.change(screen.getByLabelText('Expira em'), { target: { value: '2020-01-01T00:00' } })
    await person.click(button('Criar link'))

    expect(alias()).toHaveFocus()
    expect(alias()).toHaveAccessibleDescription(/Use de 3 a 50 letras/)
    expect(screen.getByLabelText('Expira em')).toBeInvalid()
    expect(destination()).not.toBeInvalid()
    expect(writes(requests)).toHaveLength(0)
  })

  it('should show that the alias is taken until it changes', async () => {
    const { person } = await openOptions({
      'POST /api/resources': () => problem(409, 'Alias is already in use', 'alias'),
    })

    await person.type(alias(), 'promo')
    await person.click(button('Criar link'))

    await waitFor(() => expect(alias()).toHaveAccessibleDescription(/já está em uso ou foi de um link excluído/))
    expect(destination()).not.toBeInvalid()
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()

    await person.type(alias(), '2')
    expect(alias()).not.toBeInvalid()
  })

  it('should show a refusal without a known field in a notice', async () => {
    const { person } = await openOptions({ 'POST /api/resources': () => problem(400, 'Malformed') })

    await person.click(button('Criar link'))

    expect(await screen.findByRole('alert')).toHaveTextContent('Os dados enviados não são válidos.')
    expect(destination()).not.toBeInvalid()
  })

  it('should discard the options when they are hidden', async () => {
    const { person, requests } = await openOptions()
    await person.type(alias(), 'promo')

    await person.click(button('Mais opções'))
    await person.click(button('Criar link'))

    await screen.findByRole('region', { name: 'Link criado' })
    expect(await writes(requests)[0]!.json()).toEqual({ address: 'https://example.com/a' })
  })

  it('should add the campaign parameters to the destination as they are typed', async () => {
    const { person, requests } = await openOptions()

    await person.click(button('Parâmetros de campanha (UTM)'))
    await person.type(screen.getByRole('textbox', { name: 'Origem' }), 'news letter')
    await person.type(screen.getByRole('textbox', { name: 'Mídia' }), ' email ')
    await person.tab()

    expect(destination()).toHaveValue('https://example.com/a?utm_source=news%20letter&utm_medium=email')
    await person.click(button('Criar link'))
    await screen.findByRole('region', { name: 'Link criado' })
    expect(await writes(requests)[0]!.json()).toEqual({
      address: 'https://example.com/a?utm_source=news%20letter&utm_medium=email',
    })
  })
})

describe('search', () => {
  const three = [shortLink(1), shortLink(2), shortLink(3)]
  const field = () => screen.getByRole('searchbox', { name: 'Buscar por título, código ou destino' })
  const lastQuery = (requests: Request[]) => new URL(requests.at(-1)!.url).searchParams

  it('should search from the first page and keep the text between pages', async () => {
    const requests = stubLinks(three, 2)
    const { person, router } = renderPage('/?page=2')
    await screen.findByRole('link', { name: 'http://sho.rt/code3' })
    expect(lastQuery(requests).has('search')).toBe(false)

    await person.type(field(), ' a & b {Enter}')

    await waitFor(() => expect(router.state.location.search).toBe('?search=a+%26+b'))
    await screen.findByRole('link', { name: 'http://sho.rt/code1' })
    expect(lastQuery(requests).get('search')).toBe('a & b')
    expect(lastQuery(requests).get('page')).toBe('0')

    await person.click(screen.getByRole('link', { name: 'Próxima página' }))

    await screen.findByRole('link', { name: 'http://sho.rt/code3' })
    expect(router.state.location.search).toBe('?search=a+%26+b&page=2')
    expect(lastQuery(requests).get('search')).toBe('a & b')
    expect(field()).toHaveValue('a & b')
  })

  it('should say that nothing was found and clear the search', async () => {
    stubLinks([])
    const { person, router } = renderPage('/?search=nada')
    expect(await screen.findByRole('heading', { name: 'Nenhum link encontrado' })).toBeInTheDocument()
    expect(screen.getByText(/contém “nada”/)).toBeInTheDocument()

    await person.click(button('Limpar busca'))

    expect(await screen.findByRole('heading', { name: 'Nenhum link ainda' })).toBeInTheDocument()
    expect(router.state.location.search).toBe('')
    expect(field()).toHaveValue('')
    expect(field()).toHaveFocus()
  })

  it('should leave the search after creating a link', async () => {
    stubLinks(three)
    const { person, router } = renderPage('/?search=x')

    await person.type(destination(), 'https://example.com/new')
    await person.click(button('Criar link'))

    await screen.findByRole('region', { name: 'Link criado' })
    expect(router.state.location.search).toBe('')
  })

  it('should focus the list when the edited link leaves the results', async () => {
    let edited = false
    stubLinks([shortLink(1)], 10, {
      [LIST]: () =>
        json({
          ...(!edited && { _embedded: { resourceDTOList: [shortLink(1)] } }),
          _links: {},
          page: { number: 0, size: 10, totalElements: edited ? 0 : 1, totalPages: edited ? 0 : 1 },
        }),
      'PATCH /api/resources/1': () => {
        edited = true
        return json(shortLink(1))
      },
    })
    const { person } = renderPage('/?search=x')

    await person.click(await screen.findByRole('button', { name: 'Editar link code1' }))
    await person.type(screen.getByRole('textbox', { name: 'Título' }), 'Outro')
    await person.click(button('Salvar'))

    expect(await screen.findByRole('heading', { name: 'Nenhum link encontrado' })).toBeInTheDocument()
    await waitFor(() => expect(screen.getByRole('heading', { name: 'Links criados' })).toHaveFocus())
  })
})

describe('title and expiration in the list', () => {
  it('should show them, and tell which links have expired', async () => {
    stubLinks([
      { ...shortLink(1), title: 'Campanha', expiresAt: '2999-01-15T12:00:00Z' },
      { ...shortLink(2), expiresAt: '2020-01-15T12:00:00Z' },
    ])
    renderPage()

    expect(await screen.findByRole('heading', { name: 'Campanha' })).toBeInTheDocument()
    expect(screen.getByText(/Expira em/)).toHaveTextContent('15/01/2999')
    expect(screen.getByText(/Expirou em/)).toHaveTextContent('15/01/2020')
  })

  it('should tell that a link expired when the list is loaded again', async () => {
    stubLinks([{ ...shortLink(1), expiresAt: new Date(Date.now() + 1_500).toISOString() }])
    const { queryClient } = renderPage()
    await screen.findByText(/Expira em/)

    await new Promise((resolve) => setTimeout(resolve, 1_600))
    await queryClient.invalidateQueries()

    expect(await screen.findByText(/Expirou em/)).toBeInTheDocument()
  })
})

describe('first list still loading', () => {
  it('should show a link created before the first list arrives', async () => {
    let calls = 0
    const created = shortLink(99, 'https://example.com/new')
    const list = (links: ShortLink[]) =>
      json({
        ...(links.length > 0 && { _embedded: { resourceDTOList: links } }),
        _links: {},
        page: { number: 0, size: 10, totalElements: links.length, totalPages: links.length },
      })
    let answerFirst: (response: Response) => void = () => {}
    stubLinks([], 10, {
      [LIST]: () => {
        calls += 1
        return calls === 1 ? new Promise<Response>((resolve) => (answerFirst = resolve)) : list([created])
      },
      'POST /api/resources': () => json(created, { status: 201 }),
    })
    const { person } = renderPage()

    await person.type(destination(), 'https://example.com/new')
    await person.click(button('Criar link'))
    await screen.findByRole('region', { name: 'Link criado' })
    // Read by the API before the link existed.
    answerFirst(list([]))

    expect(await screen.findByRole('link', { name: 'https://example.com/new' })).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Nenhum link ainda' })).not.toBeInTheDocument()
  })
})

describe('blocked destination', () => {
  it('should mark only the blocked links', async () => {
    stubLinks([{ ...shortLink(1), blocked: true }, shortLink(2)])
    renderPage()

    const tag = await screen.findByText('Bloqueado')
    expect(tag).toHaveTextContent('Bloqueado: o destino não é permitido, e o link não funciona')
    expect(tag.closest('li')).toHaveTextContent('http://sho.rt/code1')
  })
})

describe('QR code', () => {
  it('should draw the short address and download it', async () => {
    stubLinks([shortLink(1)])
    // jsdom does not draw.
    vi.spyOn(HTMLCanvasElement.prototype, 'getContext').mockReturnValue(null)
    vi.spyOn(HTMLCanvasElement.prototype, 'toBlob').mockImplementation((done) => done(new Blob(['png'])))
    const createUrl = vi.fn(() => 'blob:qr')
    Object.assign(URL, { createObjectURL: createUrl, revokeObjectURL: vi.fn() })
    const downloads: string[] = []
    vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function (this: HTMLAnchorElement) {
      downloads.push(this.download)
    })
    const { person } = renderPage()

    await person.click(await screen.findByRole('button', { name: 'QR code do link code1' }))
    expect(screen.getByRole('img', { name: 'QR code de http://sho.rt/code1' })).toBeInTheDocument()
    await person.click(button('Baixar PNG'))

    expect(createUrl).toHaveBeenCalledOnce()
    expect(downloads).toEqual(['qrcode-code1.png'])
  })
})

describe('editing', () => {
  it('should send only what changed, and null for what was removed', async () => {
    const link = { ...shortLink(1, 'javascript:alert(1)'), title: 'Old', expiresAt: '2020-01-15T12:00:00Z' }
    const requests = stubLinks([link])
    const { person } = renderPage()

    await person.click(await screen.findByRole('button', { name: 'Editar link code1' }))
    await person.clear(screen.getByRole('textbox', { name: 'Título' }))
    await person.click(button('Salvar'))

    expect(await screen.findByText('Link atualizado.')).toBeInTheDocument()
    expect(await writes(requests)[0]!.json()).toEqual({ title: null })
  })

  it('should just close when nothing changed', async () => {
    const requests = stubLinks([{ ...shortLink(1), expiresAt: '2999-01-15T12:00:59Z' }])
    const { person } = renderPage()

    await person.click(await screen.findByRole('button', { name: 'Editar link code1' }))
    await person.click(button('Salvar'))

    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(writes(requests)).toHaveLength(0)
  })

  it('should change the destination', async () => {
    const requests = stubLinks([shortLink(1)])
    const { person } = renderPage()

    await person.click(await screen.findByRole('button', { name: 'Editar link code1' }))
    const field = within(screen.getByRole('dialog')).getByRole('textbox', { name: 'Endereço de destino' })
    expect(field).toHaveValue('https://example.com/page-1')
    await person.clear(field)
    await person.type(field, 'https://example.com/changed')
    await person.click(button('Salvar'))

    expect(await screen.findByRole('link', { name: 'https://example.com/changed' })).toBeInTheDocument()
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(screen.getByText('Link atualizado.')).toBeInTheDocument()
    expect(writes(requests)).toHaveLength(1)
  })

  it('should close and refresh when the link no longer exists', async () => {
    const requests = stubLinks([shortLink(1)], 10, {
      'PATCH /api/resources/1': () => problem(404, 'Resource not found'),
    })
    const { person } = renderPage()

    await person.click(await screen.findByRole('button', { name: 'Editar link code1' }))
    await person.type(screen.getByRole('textbox', { name: 'Título' }), 'New')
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
    await person.type(within(dialog).getByRole('textbox', { name: 'Endereço de destino' }), '/changed')
    await person.click(within(dialog).getByRole('button', { name: 'Salvar' }))

    expect(await within(dialog).findByRole('alert')).toHaveTextContent('Aguarde 30 segundos')
    expect(dialog).toHaveAttribute('open')
    expect(within(dialog).getByRole('textbox', { name: 'Endereço de destino' })).toHaveValue('https://example.com/page-1/changed')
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
