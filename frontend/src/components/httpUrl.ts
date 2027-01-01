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
