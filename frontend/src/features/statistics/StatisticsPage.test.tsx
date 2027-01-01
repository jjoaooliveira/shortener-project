import { screen, waitFor, within } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'

import type { ShortLink, Statistics } from '../../api/client'
import { json, problem, stubApi } from '../../test/api'
import { renderRoutes } from '../../test/render'
import { LinksPage } from '../links/LinksPage'
import { addDays } from './dates'
import { StatisticsPage } from './StatisticsPage'

const ROUTE = '/links/5/statistics'
const LINK = 'GET /api/resources/5'
const STATISTICS = 'GET /api/resources/5/statistics'

function shortLink(id: number, title?: string): ShortLink {
  return {
    id,
    code: `code${id}`,
    title,
    address: `https://example.com/page-${id}`,
    createdAt: '2026-03-15T12:00:00Z',
    blocked: false,
    _links: { short: { href: `http://sho.rt/code${id}` } },
  }
}

/** As the API answers, with the same number of days that was asked. */
function statisticsFor(request: Request, changes: Partial<Statistics> = {}): Statistics {
  const query = new URL(request.url).searchParams
  const from = query.get('from')!
  const to = query.get('to')!
  const days = []
  for (let date = from; date <= to; date = addDays(date, 1)) {
    days.push({ date, clicks: 0 })
  }
  days.at(-1)!.clicks = 9
  days.at(-2)!.clicks = 3
  return {
    from,
    to,
    timeZone: query.get('timeZone')!,
    includeBots: query.get('includeBots') === 'true',
    total: 12,
    botClicks: 0,
    days,
    referrers: [{ host: 'google.com', clicks: 6 }, { clicks: 3 }],
    browsers: [
      { browser: 'CHROME', clicks: 9 },
      { browser: 'OTHER', clicks: 3 },
    ],
    devices: [{ deviceType: 'MOBILE', clicks: 12 }],
    _links: {},
    ...changes,
  }
}

const empty = { total: 0, referrers: [], browsers: [], devices: [] }

function stubStatistics(changes: Partial<Statistics> = {}, overrides: Parameters<typeof stubApi>[0] = {}) {
  return stubApi({
    [LINK]: () => json(shortLink(5, 'Campanha')),
    [STATISTICS]: (request) => json(statisticsFor(request, changes)),
    ...overrides,
  })
}

function renderPage(route = ROUTE) {
  return renderRoutes(
    [
      { path: '/', element: <LinksPage /> },
      { path: '/links/:id/statistics', element: <StatisticsPage /> },
    ],
    { route },
  )
}

const queries = (requests: Request[]) =>
  requests.filter(({ url }) => url.includes('/statistics')).map(({ url }) => new URL(url).searchParams)
const report = () => screen.findByRole('heading', { name: 'Total de cliques' })
const items = (section: string) =>
  within(screen.getByRole('region', { name: section }))
    .getAllByRole('listitem')
    .map((item) => item.textContent)

afterEach(() => {
  vi.restoreAllMocks()
  vi.useRealTimers()
})

describe('report', () => {
  it('should identify the link and show the total and how it is divided', async () => {
    stubStatistics()
    renderPage()

    await report()
    expect(await screen.findByRole('heading', { name: 'Campanha' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'http://sho.rt/code5' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'https://example.com/page-5' })).toBeInTheDocument()
    expect(within(screen.getByRole('region', { name: 'Total de cliques' })).getByText('12')).toBeInTheDocument()
    expect(items('Origens')).toEqual(['google.com 6 (50%)', 'Acesso direto 3 (25%)', 'Outras origens 3 (25%)'])
    expect(items('Navegadores')).toEqual(['Chrome 9 (75%)', 'Outros 3 (25%)'])
    expect(items('Dispositivos')).toEqual(['Celular 12 (100%)'])
    // It comes from the visitor.
    expect(screen.queryByRole('link', { name: /google/ })).not.toBeInTheDocument()
  })

  it('should not invent other origins when the listed ones make the total', async () => {
    stubStatistics({ referrers: [{ clicks: 12 }] })
    renderPage()

    await report()
    expect(items('Origens')).toEqual(['Acesso direto 12 (100%)'])
  })

  it('should give the value of each day to the keyboard', async () => {
    vi.useFakeTimers({ now: new Date('2027-01-01T12:00:00Z'), toFake: ['Date'] })
    stubStatistics()
    const { person } = renderPage()
    const chart = await screen.findByRole('slider', { name: /Cliques por dia/ })

    chart.focus()
    expect(chart).toHaveAttribute('aria-valuetext', '1 de janeiro de 2027: 9 cliques')
    await person.keyboard('{ArrowLeft}')
    expect(chart).toHaveAttribute('aria-valuetext', '31 de dezembro de 2026: 3 cliques')
    await person.keyboard('{Home}{ArrowLeft}')
    expect(chart).toHaveAttribute('aria-valuetext', '3 de dezembro de 2026: 0 cliques')
    expect(chart).toHaveAttribute('aria-valuenow', '1')
  })

  it('should show every day in a table', async () => {
    stubStatistics()
    const { person } = renderPage(`${ROUTE}?period=7`)

    await person.click(await screen.findByRole('button', { name: 'Ver dias em tabela' }))

    const rows = within(screen.getByRole('table')).getAllByRole('row')
    expect(rows).toHaveLength(8)
    expect(rows.at(-1)).toHaveTextContent(/\d{4}9$/)
  })

  it('should say that there are no clicks, without an empty chart', async () => {
    stubStatistics({ ...empty, botClicks: 1 })
    renderPage()

    expect(await screen.findByRole('heading', { name: 'Nenhum clique no período' })).toBeInTheDocument()
    expect(screen.getByText('Sem contar 1 acesso de bots no período.')).toBeInTheDocument()
    expect(screen.queryByRole('slider')).not.toBeInTheDocument()
  })
})

describe('filters', () => {
  it('should ask for the last 30 days in the time zone of the browser', async () => {
    // Still the day before in São Paulo.
    vi.useFakeTimers({ now: new Date('2027-01-01T01:00:00Z'), toFake: ['Date'] })
    const options = new Intl.DateTimeFormat().resolvedOptions()
    vi.spyOn(Intl.DateTimeFormat.prototype, 'resolvedOptions').mockReturnValue({
      ...options,
      timeZone: 'America/Sao_Paulo',
    })
    const requests = stubStatistics()
    renderPage(`${ROUTE}?period=99&bots=maybe`)

    await report()
    expect(Object.fromEntries(queries(requests)[0]!)).toEqual({
      from: '2026-12-02',
      to: '2026-12-31',
      timeZone: 'America/Sao_Paulo',
      includeBots: 'false',
    })
    expect(screen.getByRole('radio', { name: '30 dias' })).toBeChecked()
    expect(screen.getByText(/De 2 de dezembro de 2026 a 31 de dezembro de 2026/)).toBeInTheDocument()
  })

  it('should read the filters from the address', async () => {
    const requests = stubStatistics({ botClicks: 3 })
    renderPage(`${ROUTE}?period=365&bots=true`)

    await report()
    const query = queries(requests)[0]!
    expect(addDays(query.get('from')!, 364)).toBe(query.get('to'))
    expect(query.get('includeBots')).toBe('true')
    expect(screen.getByRole('radio', { name: '12 meses' })).toBeChecked()
    expect(screen.getByRole('checkbox', { name: 'Incluir bots' })).toBeChecked()
    expect(screen.getByText('Inclui 3 acessos de bots.')).toBeInTheDocument()
  })

  it('should keep the previous numbers, dimmed, while the new period loads', async () => {
    let answer: () => void = () => {}
    stubStatistics(
      {},
      {
        [STATISTICS]: (request) =>
          request.url.includes('includeBots=true')
            ? new Promise((resolve) => {
                answer = () => resolve(json(statisticsFor(request, { total: 15, botClicks: 3 })))
              })
            : json(statisticsFor(request, { botClicks: 3 })),
      },
    )
    const { person, router } = renderPage(`${ROUTE}?period=7`)
    expect(await screen.findByText('Sem contar 3 acessos de bots no período.')).toBeInTheDocument()

    await person.click(screen.getByRole('checkbox', { name: 'Incluir bots' }))

    expect(router.state.location.search).toBe('?period=7&bots=true')
    const total = screen.getByRole('region', { name: 'Total de cliques' })
    expect(within(total).getByText('12')).toBeInTheDocument()
    expect(total.parentElement).toHaveAttribute('aria-busy', 'true')

    answer()
    expect(await within(total).findByText('15')).toBeInTheDocument()
    expect(total.parentElement).toHaveAttribute('aria-busy', 'false')
  })
})

describe('failures', () => {
  it('should show the error and try again', async () => {
    let fail = true
    stubStatistics(
      {},
      { [STATISTICS]: (request) => (fail ? problem(403, 'No access') : json(statisticsFor(request))) },
    )
    const { person } = renderPage()
    expect(await screen.findByRole('alert')).toHaveTextContent('Você não tem permissão para fazer isso.')

    fail = false
    await person.click(screen.getByRole('button', { name: 'Tentar de novo' }))

    await report()
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Estatísticas do link' })).toHaveFocus()
  })

  it('should keep the error of a new period while it tries again', async () => {
    const answers: ((response: Response) => void)[] = []
    stubStatistics(
      {},
      {
        [STATISTICS]: (request) => {
          const query = new URL(request.url).searchParams
          return query.get('from') === addDays(query.get('to')!, -6)
            ? new Promise<Response>((resolve) => answers.push(resolve))
            : json(statisticsFor(request))
        },
      },
    )
    const { person } = renderPage()
    await report()
    await person.click(screen.getByRole('radio', { name: '7 dias' }))
    await waitFor(() => expect(answers).toHaveLength(1))
    answers[0]!(problem(403, 'No access'))
    await screen.findByRole('alert')

    await person.click(screen.getByRole('button', { name: 'Tentar de novo' }))
    await waitFor(() => expect(answers).toHaveLength(2))

    expect(screen.getByRole('alert')).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Total de cliques' })).not.toBeInTheDocument()

    answers[1]!(problem(403, 'No access'))
  })

  it('should show the numbers even if the link itself does not load', async () => {
    stubStatistics({}, { [LINK]: () => problem(403, 'No access') })
    renderPage()

    await report()
    expect(await screen.findByRole('alert')).toBeInTheDocument()
  })

  it('should offer the way back when the link does not exist', async () => {
    stubStatistics(
      {},
      {
        [LINK]: () => new Response(null, { status: 404 }),
        [STATISTICS]: () => new Response(null, { status: 404 }),
      },
    )
    renderPage()

    expect(await screen.findByRole('heading', { name: 'Link não encontrado' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Voltar aos links' })).toHaveAttribute('href', '/')
  })

  it.each(['abc', '0', '-1', '1.5', '99999999999999999999'])('should not call the API for the id %s', (id) => {
    const requests = stubStatistics()
    renderPage(`/links/${id}/statistics`)

    expect(screen.getByRole('heading', { name: 'Link não encontrado' })).toBeInTheDocument()
    expect(requests).toHaveLength(0)
  })
})

describe('navigation', () => {
  it('should come from the list and go back to the same page and search', async () => {
    stubStatistics(
      {},
      {
        'GET /api/customers/me/resources': () =>
          json({
            _embedded: { resourceDTOList: [shortLink(5)] },
            _links: {},
            page: { number: 1, size: 10, totalElements: 11, totalPages: 2 },
          }),
      },
    )
    const { person, router } = renderPage('/?search=promo&page=2')

    await person.click(await screen.findByRole('link', { name: 'Estatísticas do link code5' }))
    await report()
    expect(router.state.location.pathname).toBe(ROUTE)
    await person.click(screen.getByRole('radio', { name: '90 dias' }))
    await person.click(screen.getByRole('link', { name: 'Voltar aos links' }))

    expect(router.state.location).toMatchObject({ pathname: '/', search: '?search=promo&page=2' })
  })

  it('should never show the numbers of another link', async () => {
    stubStatistics(
      {},
      {
        'GET /api/resources/6': () => new Promise(() => {}),
        'GET /api/resources/6/statistics': () => new Promise(() => {}),
      },
    )
    const { router } = renderPage()
    await report()

    await router.navigate('/links/6/statistics')

    await waitFor(() => expect(screen.queryByText('Total de cliques')).not.toBeInTheDocument())
    expect(screen.queryByText('Campanha')).not.toBeInTheDocument()
    expect(screen.getByRole('status')).toHaveTextContent('Carregando as estatísticas…')
  })
})
