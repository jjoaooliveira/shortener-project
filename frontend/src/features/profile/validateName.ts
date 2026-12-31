/** The limits of Name.java, to answer without a request. The API has the last word. */
const MAX_LENGTH = 255

/** What is wrong with the name, or nothing. */
export function validateName(value: string): string | undefined {
  const name = value.trim()
  if (!name) {
    return 'Informe seu nome.'
  }
  // Counted in UTF-16 units, as Java does.
  if (name.length > MAX_LENGTH) {
    return `O nome pode ter no máximo ${MAX_LENGTH} caracteres.`
  }
  return undefined
}

/** The API explains a refusal in English, so the page has its own words. */
export const REFUSED_NAME = `O servidor recusou este nome. Confira se ele está preenchido e tem até ${MAX_LENGTH} caracteres.`
