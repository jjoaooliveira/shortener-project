const numberFormat = new Intl.NumberFormat('pt-BR')
const percentFormat = new Intl.NumberFormat('pt-BR', { style: 'percent', maximumFractionDigits: 0 })

export function formatNumber(value: number): string {
  return numberFormat.format(value)
}

export function formatClicks(clicks: number): string {
  return `${formatNumber(clicks)} ${clicks === 1 ? 'clique' : 'cliques'}`
}

export function formatShare(clicks: number, total: number): string {
  const share = total > 0 ? clicks / total : 0
  return share > 0 && share < 0.01 ? '<1%' : percentFormat.format(share)
}

/** Whole and round values from zero to at least the maximum, with at most four intervals. */
export function axisTicks(max: number): number[] {
  let step = 1
  for (let power = 1; max / step > 4; power *= 10) {
    step = [power, 2 * power, 5 * power].find((candidate) => max / candidate <= 4) ?? step
  }
  const intervals = Math.max(1, Math.ceil(max / step))
  return Array.from({ length: intervals + 1 }, (_, index) => index * step)
}
