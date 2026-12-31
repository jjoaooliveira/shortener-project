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

let rateLimited: string[] = []

test.beforeEach(({ context }) => {
  rateLimited = []
  context.on('response', (response) => {
    if (response.status() === 429) {
      rateLimited.push(response.url())
    }
  })
})

test.afterEach(() => {
  expect(
    rateLimited,
    'the API refused requests by the rate limit: wait a minute, or raise SHORTENER_RATELIMIT_CAPACITY (see .env.example)',
  ).toEqual([])
})

test('a new person manages a short link from the registration to the logout', async ({ page, context, request }) => {
  const account = newAccount()
  const tokens = collectTokens(context)
  const destination = `https://example.com/e2e/${account.username}`
  // Long and without spaces, the worst case for a narrow screen. The API accepts up to 255 characters.
  const longDestination = `${destination}/${'destino'.repeat(25)}`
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
    const dialog = page.getByRole('dialog', { name: 'Editar destino' })
    await dialog.getByRole('textbox', { name: 'Novo endereço de destino' }).fill(longDestination)
    await dialog.getByRole('button', { name: 'Salvar' }).click()

    await expect(dialog).toBeHidden()
    await expect(item().getByRole('link', { name: longDestination })).toBeVisible()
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
    const boxes = await Promise.all(
      ['Copiar', 'Editar', 'Excluir'].map((action) =>
        item().getByRole('button', { name: `${action} link ${code}` }).boundingBox(),
      ),
    )
    expect(new Set(boxes.map((box) => box?.y)).size, 'lines taken by the buttons of a link').toBe(1)

    await page.setViewportSize(wide)
    await screenshot(page, 'painel-1280')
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
