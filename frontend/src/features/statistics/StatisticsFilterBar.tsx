import { type Period, periods } from './period'

interface StatisticsFilterBarProps {
  period: Period
  includeBots: boolean
  onChange: (period: Period, includeBots: boolean) => void
}

export function StatisticsFilterBar({ period, includeBots, onChange }: StatisticsFilterBarProps) {
  return (
    <div className="mb-4 flex flex-wrap items-end gap-x-6 gap-y-2">
      <fieldset>
        <legend className="mb-1 font-medium">Período</legend>
        <div className="flex flex-wrap gap-x-4">
          {periods.map(({ days, label }) => (
            <label key={days} className="flex min-h-11 cursor-pointer items-center gap-2">
              <input
                type="radio"
                name="period"
                checked={days === period}
                onChange={() => onChange(days, includeBots)}
                className="size-4 accent-accent"
              />
              {label}
            </label>
          ))}
        </div>
      </fieldset>
      <label className="flex min-h-11 cursor-pointer items-center gap-2">
        <input
          type="checkbox"
          checked={includeBots}
          onChange={(event) => onChange(period, event.target.checked)}
          className="size-4 accent-accent"
        />
        Incluir bots
      </label>
    </div>
  )
}
