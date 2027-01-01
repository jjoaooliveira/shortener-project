// Roda no build da imagem e grava em nginx/csp/ as partes da CSP que dependem do que foi compilado:
// assim, a origem do provedor é sempre a do bundle, e o hash, o do <style> que vai na imagem.
import { createHash } from 'node:crypto'
import { mkdirSync, readdirSync, readFileSync, writeFileSync } from 'node:fs'

const nginx = new URL('../', import.meta.url)
const arquivo = (caminho) => new URL(caminho, nginx)

const provedor = process.env.VITE_OIDC_AUTHORITY
if (!URL.canParse(provedor) || !/^https?:$/.test(new URL(provedor).protocol)) {
  throw new Error(`VITE_OIDC_AUTHORITY deve ser um endereço http:// ou https://, e não "${provedor ?? ''}".`)
}

const hashes = readdirSync(arquivo('errors/')).flatMap((pagina) => {
  // O navegador calcula o hash com LF, mesmo que o arquivo tenha CRLF.
  const html = readFileSync(arquivo(`errors/${pagina}`), 'utf8').replaceAll('\r\n', '\n')
  const estilos = [...html.matchAll(/<style>(.*?)<\/style>/gs)].map(([, css]) => css)
  if (estilos.length === 0) {
    throw new Error(`errors/${pagina}: nenhum <style> sem atributos; confira este script.`)
  }
  return estilos.map((css) => `'sha256-${createHash('sha256').update(css).digest('base64')}'`)
})

mkdirSync(arquivo('csp/'), { recursive: true })
writeFileSync(arquivo('csp/origem-oidc'), new URL(provedor).origin)
writeFileSync(arquivo('csp/estilos-erro'), [...new Set(hashes)].join(' '))
