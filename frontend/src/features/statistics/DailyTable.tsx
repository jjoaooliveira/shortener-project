import { useState } from 'react'

import type { DayClicks } from '../../api/client'
import { Disclosure } from '../../components/Disclosure'
import { formatFullDate } from './dates'
import { formatNumber } from './numbers'

/** The same values as the chart, in text. */
export function DailyTable({ days }: { days: DayClicks[] }) {
  const [open, setOpen] = useState(false)

  return (
    <Disclosure label="Ver dias em tabela" open={open} onToggle={setOpen}>
      {/* With the focus, the keyboard scrolls it. */}
      <div
        role="region"
        aria-label="Tabela de cliques por dia"
        tabIndex={0}
        className="max-h-80 overflow-y-auto rounded-md border border-line"
      >
        <table className="w-full">
          <thead className="sticky top-0 bg-page text-left">
            <tr>
              <th scope="col" className="px-3 py-2">
                Dia
              </th>
              <th scope="col" className="px-3 py-2 text-right">
                Cliques
              </th>
            </tr>
          </thead>
          <tbody>
            {days.map(({ date, clicks }) => (
              <tr key={date} className="border-t border-line">
                <th scope="row" className="px-3 py-1.5 text-left font-normal">
                  {formatFullDate(date)}
                </th>
                <td className="px-3 py-1.5 text-right tabular-nums">{formatNumber(clicks)}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </Disclosure>
  )
}
