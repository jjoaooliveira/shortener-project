/** Same limit as the server, in Address.java. */
const MAX_LENGTH = 2048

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
  if (encodedLength(value) > MAX_LENGTH) {
    return `Use um endereço de até ${MAX_LENGTH} caracteres. Os acentuados contam mais de uma vez.`
  }
  if (!isHttpUrl(value)) {
    return 'Use um endereço completo, começando com http:// ou https://.'
  }
  return undefined
}

/** As the server counts: each byte of a character outside ASCII becomes "%XX" in the redirect. */
function encodedLength(value: string): number {
  return new TextEncoder().encode(value).reduce((total, byte) => total + (byte < 128 ? 1 : 3), 0)
}
