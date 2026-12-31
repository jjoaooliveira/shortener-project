/** Same limit as the server, in Address.java. */
const MAX_LENGTH = 255

export function isHttpUrl(value: string): boolean {
  if (!/^https?:\/\//i.test(value)) {
    return false
  }
  try {
    new URL(value)
    return true
  } catch {
    return false
  }
}

/** A light check before sending; the server has the final word. */
export function addressProblem(value: string): string | undefined {
  if (!value) {
    return 'Informe o endereço de destino.'
  }
  if (value.length > MAX_LENGTH) {
    return `Use um endereço de até ${MAX_LENGTH} caracteres.`
  }
  if (!isHttpUrl(value)) {
    return 'Use um endereço completo, começando com http:// ou https://.'
  }
  return undefined
}

/** The API explains a refusal in English, so the page has its own words. */
export const REFUSED_ADDRESS =
  'O servidor recusou este endereço. Confira se ele está completo, usa http ou https e tem até 255 caracteres.'
