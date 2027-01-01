import { useId } from 'react'

import { formatNumber, formatShare } from './numbers'

interface BreakdownProps {
  title: string
  items: { label: string; clicks: number }[]
  total: number
}

/** How the clicks are divided. The bars only repeat the percentages, which are also in text. */
export function Breakdown({ title, items, total }: BreakdownProps) {
  const headingId = useId()

  return (
    <section aria-labelledby={headingId} className="min-w-0 rounded-lg border border-line bg-white p-4">
      <h2 id={headingId} className="mb-3 text-lg font-semibold">
        {title}
      </h2>
      <ul className="grid gap-3">
        {items.map(({ label, clicks }) => (
          <li key={label}>
            <div className="flex justify-between gap-3">
              <span className="min-w-0 wrap-anywhere">{label}</span>{' '}
              <span className="shrink-0 tabular-nums">
                {formatNumber(clicks)} <span className="text-muted">({formatShare(clicks, total)})</span>
              </span>
            </div>
            <div aria-hidden="true" className="mt-1 h-2 rounded-r-sm bg-accent-soft">
              <div
                className="h-full min-w-0.5 rounded-r-sm bg-accent forced-colors:bg-[CanvasText]"
                style={{ width: `${total > 0 ? (clicks / total) * 100 : 0}%` }}
              />
            </div>
          </li>
        ))}
      </ul>
    </section>
  )
}
