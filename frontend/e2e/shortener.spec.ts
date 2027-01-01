import { expect, test } from '@playwright/test'

import {
  collectTokens,
  expectNoHorizontalScroll,
  expectNoStoredTokens,
  expectRedirect,
  newAccount,
  register,
  screenshot,
} from './support'

const browserUserAgent =
  'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Safari/537.36'

let rateLimited: string[] = []
let cspViolations: string[] = []

test.beforeEach(({ context }) => {
  rateLimited = []
  cspViolations = []
  context.on('response', (response) => {
    if (response.status() === 429) {
      rateLimited.push(response.url())
    }
  })
  // From every tab and iframe, so the silent renewal counts too.
  context.on('console', (message) => {
    if (message.text().includes('Content Security Policy')) {
      cspViolations.push(message.text())
    }
  })
})

test.afterEach(() => {
  expect(
    rateLimited,
    'the API refused requests by the rate limit: wait a minute, or raise SHORTENER_RATELIMIT_CAPACITY (see .env.example)',
  ).toEqual([])
  expect(cspViolations, 'refused by the Content-Security-Policy of nginx (frontend/nginx/templates)').toEqual([])
})

test('a new person manages a short link from the registration to the logout', async ({ page, context, request }) => {
  const account = newAccount()
  const tokens = collectTokens(context)
  const destination = `https://example.com/e2e/${account.username}`
  // Long and without spaces, the worst case for a narrow screen. UTM parameters easily pass the 255 characters of the past.
  const longDestination = `${destination}/${'destino'.repeat(50)}`
  const longName = `Maria ${'Aparecida'.repeat(8)}`

  const created = page.getByRole('region', { name: 'Link criado' })
  const header = page.getByRole('banner')
  let shortUrl = ''
  let code = ''
  const item = () =>
    page.getByRole('listitem').filter({ has: page.getByRole('button', { name: `Editar link ${code}` }) })

  await test.step('registers, verifies the e-mail and enters', async () => {
    await page.goto('/')
    await expect(page.getByRole('button', { name: 'Entrar' })).toBeVisible()
    await screenshot(page, 'login')

    await register(page, request, account)

    await expect(page.getByRole('heading', { name: 'Seus links' })).toBeVisible()
    await expect(header.getByText('Ana Teste')).toBeVisible()
  })

  await test.step('creates a link, which redirects', async () => {
    await page.getByRole('textbox', { name: 'Endereço de destino' }).fill(destination)
    await page.getByRole('button', { name: 'Criar link' }).click()

    await expect(created.getByRole('button', { name: 'Copiar novo link' })).toBeVisible()
    shortUrl = await created.getByRole('link').innerText()
    expect(shortUrl).toMatch(/^http:\/\/localhost:8080\/[\w-]{8}$/)
    code = shortUrl.slice(shortUrl.lastIndexOf('/') + 1)
    await expect(item().getByRole('link', { name: destination })).toBeVisible()
    await expectRedirect(request, shortUrl, destination)
  })

  await test.step('stays signed in after a reload, without tokens in the storage', async () => {
    await expectNoStoredTokens(page, tokens)
    const before = tokens.length

    await page.reload()

    await expect(item().getByRole('link', { name: destination })).toBeVisible()
    await expect(page).toHaveURL('/app/')
    // The new tokens came from the session of the provider, not from anything kept here.
    await expect.poll(() => tokens.length).toBeGreaterThan(before)
    await expectNoStoredTokens(page, tokens)
  })

  await test.step('changes the destination', async () => {
    await page.getByRole('button', { name: `Editar link ${code}` }).click()
    const dialog = page.getByRole('dialog', { name: 'Editar link' })
    await dialog.getByRole('textbox', { name: 'Endereço de destino' }).fill(longDestination)
    await dialog.getByRole('button', { name: 'Salvar' }).click()

    await expect(dialog).toBeHidden()
    await expect(item().getByRole('link', { name: longDestination })).toBeVisible()
    await expectRedirect(request, shortUrl, longDestination)
  })

  await test.step('creates a link with every option, finds it and downloads its QR code', async () => {
    const alias = `promo-${account.username}`.slice(0, 50)
    const aliasItem = page.getByRole('listitem').filter({ hasText: 'Campanha de teste' })
    await page.getByRole('textbox', { name: 'Endereço de destino' }).fill('https://example.com/campaign')
    await page.getByRole('button', { name: 'Mais opções' }).click()
    await page.getByRole('textbox', { name: 'Alias' }).fill('API')
    await page.getByRole('textbox', { name: 'Título' }).fill('Campanha de teste')
    await page.getByLabel('Expira em').fill('2999-01-01T10:00')
    await page.getByRole('button', { name: 'Parâmetros de campanha (UTM)' }).click()
    await page.getByRole('textbox', { name: 'Origem' }).fill('e2e')
    await screenshot(page, 'criar-opcoes')
    await page.getByRole('button', { name: 'Criar link' }).click()
    await expect(page.getByRole('textbox', { name: 'Alias' })).toHaveAccessibleDescription(/recusou este alias/)

    await page.getByRole('textbox', { name: 'Alias' }).fill(alias)
    await page.getByRole('button', { name: 'Criar link' }).click()
    await expect(created.getByRole('link', { name: `http://localhost:8080/${alias}` })).toBeVisible()
    await expectRedirect(request, `http://localhost:8080/${alias}`, 'https://example.com/campaign?utm_source=e2e')

    await page.getByRole('searchbox').fill('CAMPANHA')
    await page.getByRole('button', { name: 'Buscar' }).click()
    await expect(page).toHaveURL('/app/?search=CAMPANHA')
    await expect(item()).toBeHidden()
    await expect(aliasItem).toContainText('Expira em')

    await aliasItem.getByRole('button', { name: 'QR code do link' }).click()
    await screenshot(page, 'qr-code')
    const download = page.waitForEvent('download')
    await page.getByRole('button', { name: 'Baixar PNG' }).click()
    expect((await download).suggestedFilename()).toBe(`qrcode-${alias}.png`)
    await page.getByRole('button', { name: 'Fechar' }).click()

    await aliasItem.getByRole('button', { name: 'Excluir link' }).click()
    await page.getByRole('dialog').getByRole('button', { name: 'Excluir', exact: true }).click()
    await expect(page.getByRole('heading', { name: 'Nenhum link encontrado' })).toBeVisible()
    await page.getByRole('button', { name: 'Limpar busca' }).click()
    await expect(item()).toBeVisible()
  })

  await test.step('shows the friendly page after the expiration', async () => {
    // Through the API, because the field works in minutes and the test would have to wait for one.
    const list = page.waitForRequest((sent) => sent.url().includes('/api/customers/me/resources'))
    await page.reload()
    const headers = { Authorization: (await (await list).allHeaders())['authorization']! }
    const links = (await (await request.get('/api/customers/me/resources', { headers })).json()) as {
      _embedded: { resourceDTOList: { id: number; code: string }[] }
    }
    const { id } = links._embedded.resourceDTOList.find((link) => link.code === code)!
    const expiresAt = new Date(Date.now() + 2_000).toISOString()
    const changed = await request.patch(`/api/resources/${id}`, { headers, data: { expiresAt } })
    expect(changed.status()).toBe(200)

    const visitor = await context.newPage()
    await expect.poll(async () => (await request.get(shortUrl, { maxRedirects: 0 })).status()).toBe(410)
    expect((await visitor.goto(shortUrl))?.status()).toBe(410)
    await expect(visitor.getByRole('heading', { name: 'Link expirado' })).toBeVisible()
    await screenshot(visitor, 'link-expirado')
    await visitor.close()

    await page.reload()
    await expect(item()).toContainText('Expirou em')
    await page.getByRole('button', { name: `Editar link ${code}` }).click()
    const dialog = page.getByRole('dialog', { name: 'Editar link' })
    // Without a date, it works again.
    await dialog.getByLabel('Expira em').fill('')
    await dialog.getByRole('button', { name: 'Salvar' }).click()
    await expect(dialog).toBeHidden()
    await expectRedirect(request, shortUrl, longDestination)
  })

  await test.step('changes the name, which the header shows', async () => {
    await page.getByRole('navigation').getByRole('link', { name: 'Perfil' }).click()
    const name = page.getByRole('textbox', { name: 'Nome' })
    await name.fill(longName)
    await page.getByRole('button', { name: 'Salvar nome' }).click()

    await expect(page.getByText('Nome atualizado.')).toBeVisible()
    await expect(header.getByText(longName)).toBeVisible()
    await screenshot(page, 'perfil-1280')
  })

  await test.step('has no horizontal scroll at 320px', async () => {
    const wide = page.viewportSize()!
    await page.setViewportSize({ width: 320, height: 640 })
    await expect(page.getByRole('textbox', { name: 'Nome' })).toHaveValue(longName)
    await screenshot(page, 'perfil-320')
    await expectNoHorizontalScroll(page)

    await page.getByRole('navigation').getByRole('link', { name: 'Links' }).click()
    await expect(item().getByRole('link', { name: longDestination })).toBeVisible()
    await screenshot(page, 'painel-320')
    await expectNoHorizontalScroll(page)
    const actions = [
      ...['Copiar link', 'QR code do link', 'Editar link', 'Excluir link'].map((action) =>
        item().getByRole('button', { name: `${action} ${code}` }),
      ),
      item().getByRole('link', { name: `Estatísticas do link ${code}` }),
    ]
    const boxes = await Promise.all(actions.map((action) => action.boundingBox()))
    expect(new Set(boxes.map((box) => box?.y)).size, 'lines taken by the buttons of a link').toBe(3)

    await page.setViewportSize(wide)
    await screenshot(page, 'painel-1280')
  })

  await test.step('shows the statistics of the visits', async () => {
    const visits = 3
    for (let visit = 0; visit < visits; visit++) {
      // The default User-Agent of this client may count as a bot.
      const response = await request.get(shortUrl, {
        maxRedirects: 0,
        headers: { 'User-Agent': browserUserAgent, Referer: 'https://news.example.org/post' },
      })
      expect(response.status()).toBe(302)
    }

    await page.getByRole('link', { name: `Estatísticas do link ${code}` }).click()
    await expect(page.getByRole('heading', { name: 'Estatísticas do link' })).toBeVisible()
    await expect(page.getByRole('link', { name: longDestination })).toBeVisible()
    const origin = page.getByRole('region', { name: 'Origens' }).getByRole('listitem').filter({ hasText: 'news.example.org' })
    // The clicks are saved after the redirect. The interval spares the rate limit.
    await expect(async () => {
      await page.reload()
      await expect(origin).toContainText(`${visits} (`, { timeout: 3_000 })
    }).toPass({ intervals: [2_000], timeout: 30_000 })
    // The other visits of this test may count too, depending on how their client is classified.
    const total = Number(await page.getByRole('region', { name: 'Total de cliques' }).getByText(/^\d+$/).innerText())
    expect(total).toBeGreaterThanOrEqual(visits)
    await screenshot(page, 'estatisticas-1280')

    const wide = page.viewportSize()!
    await page.setViewportSize({ width: 320, height: 640 })
    await expectNoHorizontalScroll(page)
    await screenshot(page, 'estatisticas-320')
    // Not check(), which expects the change at once: the filter comes from the address, updated a moment later.
    const year = page.getByRole('radio', { name: '12 meses' })
    await year.click()
    await expect(year).toBeChecked()
    await expect(page).toHaveURL(/\?period=365$/)
    await expect(page.getByRole('slider')).toHaveAttribute('aria-valuemax', '365')
    await expectNoHorizontalScroll(page)
    await screenshot(page, 'estatisticas-12-meses-320')
    await page.setViewportSize(wide)
    await screenshot(page, 'estatisticas-12-meses-1280')

    await page.getByRole('link', { name: 'Voltar aos links' }).click()
    await expect(item()).toBeVisible()
  })

  await test.step('deletes the link, whose address then shows the friendly page', async () => {
    await page.getByRole('button', { name: `Excluir link ${code}` }).click()
    const dialog = page.getByRole('dialog', { name: 'Excluir link' })
    await dialog.getByRole('button', { name: 'Excluir', exact: true }).click()

    await expect(dialog).toBeHidden()
    await expect(page.getByRole('button', { name: `Editar link ${code}` })).toBeHidden()

    const visitor = await context.newPage()
    const response = await visitor.goto(shortUrl)
    expect(response?.status()).toBe(404)
    await expect(visitor.getByRole('heading', { name: 'Link não encontrado' })).toBeVisible()
    await screenshot(visitor, 'link-nao-encontrado')
    await visitor.close()
  })

  await test.step('logs out in every tab, and a reload does not bring the session back', async () => {
    const otherTab = await context.newPage()
    await otherTab.goto('/app/')
    await expect(otherTab.getByRole('heading', { name: 'Seus links' })).toBeVisible()
    await expect(otherTab.getByRole('heading', { name: 'Nenhum link ainda' })).toBeVisible()

    await header.getByRole('button', { name: 'Sair' }).click()
    const enter = page.getByRole('button', { name: 'Entrar' })
    await expect(enter).toBeVisible()
    await expect(otherTab.getByRole('button', { name: 'Entrar' })).toBeVisible()
    await expect(otherTab.getByRole('heading', { name: 'Seus links' })).toBeHidden()
    await otherTab.close()

    await page.reload()
    await expect(enter).toBeVisible()
    await expectNoStoredTokens(page, tokens)

    // The session of the provider ended too: it asks for the password again.
    await enter.click()
    await expect(page.getByRole('heading', { name: 'Sign in to your account' })).toBeVisible()
  })
})

test('a registration finished in the tab opened by the e-mail enters in both tabs', async ({ page, context, request }) => {
  const emailTab = await context.newPage()
  await page.goto('/')

  await register(page, request, newAccount(), emailTab)

  // This tab did not start the login, so it cannot use the answer, but the provider has a session.
  await expect(emailTab.getByRole('heading', { name: 'Seus links' })).toBeVisible()
  // The page of the provider notices the login and returns with "authentication_expired".
  await page.bringToFront()
  await expect(page.getByRole('heading', { name: 'Seus links' })).toBeVisible()
})
