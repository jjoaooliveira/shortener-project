import { type KeyboardEvent, type PointerEvent, useLayoutEffect, useRef, useState } from 'react'

import type { DayClicks } from '../../api/client'
import { formatDayMonth, formatFullDate, formatMonthYear } from './dates'
import { axisTicks, formatClicks, formatNumber } from './numbers'

/** Below this the bars of a long period would blend, so the chart scrolls inside its own area. */
const MIN_DAY_WIDTH = 2
const WEEK = 7
/** From here on the dates are marked by month, and the chart only fits a wide screen. */
const LONG_PERIOD = 93

/**
 * One bar per day. The whole plot is a single stop of the keyboard: the arrows go through the days, whose value
 * appears above it, as with the pointer.
 */
export function DailyChart({ days }: { days: DayClicks[] }) {
  const [active, setActive] = useState<number>()
  const scrollerRef = useRef<HTMLDivElement>(null)
  const last = days.length - 1
  const peak = days.reduce((best, day) => (day.clicks > best.clicks ? day : best))
  const ticks = axisTicks(peak.clicks)
  const top = ticks.at(-1)!
  const activeDay = active === undefined ? undefined : days[active]
  const current = activeDay ?? days[last]!

  // When it does not fit, starts at the most recent days.
  useLayoutEffect(() => {
    const scroller = scrollerRef.current!
    scroller.scrollLeft = scroller.scrollWidth
  }, [])

  function moveTo(index: number) {
    setActive(index)
    const scroller = scrollerRef.current!
    const center = ((index + 0.5) / days.length) * scroller.scrollWidth
    if (center < scroller.scrollLeft || center > scroller.scrollLeft + scroller.clientWidth) {
      scroller.scrollLeft = center - scroller.clientWidth / 2
    }
  }

  function onKeyDown(event: KeyboardEvent) {
    const from = active ?? last
    const targets: Record<string, number> = {
      ArrowLeft: from - 1,
      ArrowDown: from - 1,
      ArrowRight: from + 1,
      ArrowUp: from + 1,
      PageDown: from - WEEK,
      PageUp: from + WEEK,
      Home: 0,
      End: last,
    }
    const target = targets[event.key]
    if (target !== undefined) {
      event.preventDefault()
      moveTo(Math.min(last, Math.max(0, target)))
    }
  }

  function onPointer(event: PointerEvent<HTMLElement>) {
    const { left, width } = event.currentTarget.getBoundingClientRect()
    const index = Math.floor(((event.clientX - left) / width) * days.length)
    setActive(Math.min(last, Math.max(0, index)))
  }

  return (
    <div>
      <p className="mb-3 min-h-12 sm:min-h-6">
        {activeDay ? (
          <>
            <strong>{formatClicks(activeDay.clicks)}</strong> em {formatFullDate(activeDay.date)}
          </>
        ) : (
          <>
            Maior dia: <strong>{formatClicks(peak.clicks)}</strong> em {formatFullDate(peak.date)}
          </>
        )}
      </p>
      {days.length >= LONG_PERIOD && (
        <p className="mb-2 text-sm text-muted lg:hidden">Deslize o gráfico para o lado para ver os dias anteriores.</p>
      )}
      <div className="flex gap-2 text-xs text-muted tabular-nums">
        <div aria-hidden="true" className="relative mt-2 h-48 shrink-0">
          {/* Only gives the column its width. */}
          <span className="invisible">{formatNumber(top)}</span>
          {ticks.map((tick) => (
            <span
              key={tick}
              className="absolute right-0 translate-y-1/2 leading-none"
              style={{ bottom: `${(tick / top) * 100}%` }}
            >
              {formatNumber(tick)}
            </span>
          ))}
        </div>
        <div ref={scrollerRef} className="min-w-0 flex-1 overflow-x-auto">
          <div style={{ minWidth: days.length * MIN_DAY_WIDTH }}>
            <div
              role="slider"
              tabIndex={0}
              aria-label="Cliques por dia. Use as setas para percorrer os dias."
              aria-valuemin={1}
              aria-valuemax={days.length}
              aria-valuenow={(active ?? last) + 1}
              aria-valuetext={`${formatFullDate(current.date)}: ${formatClicks(current.clicks)}`}
              onKeyDown={onKeyDown}
              onFocus={() => setActive((index) => index ?? last)}
              onBlur={() => setActive(undefined)}
              onPointerMove={onPointer}
              onPointerDown={onPointer}
              onPointerLeave={(event) => {
                // After a tap, or with the focus here, the day stays chosen.
                if (event.pointerType === 'mouse' && document.activeElement !== event.currentTarget) {
                  setActive(undefined)
                }
              }}
              className="relative mt-2 flex h-48 items-end focus-visible:-outline-offset-2"
            >
              {ticks.map((tick) => (
                <span
                  key={tick}
                  className={`absolute inset-x-0 border-t ${tick === 0 ? 'border-control' : 'border-line'}`}
                  style={{ bottom: `${(tick / top) * 100}%` }}
                />
              ))}
              {days.map(({ date, clicks }, index) => (
                <span
                  key={date}
                  className={`relative flex h-full min-w-0 flex-1 items-end justify-center ${index === active ? 'bg-accent/15 forced-colors:bg-[Highlight]' : ''}`}
                >
                  {clicks > 0 && (
                    <span
                      className="min-h-0.5 w-[70%] max-w-6 rounded-t-sm bg-accent forced-colors:bg-[CanvasText]"
                      style={{ height: `${(clicks / top) * 100}%` }}
                    />
                  )}
                </span>
              ))}
            </div>
            <div aria-hidden="true" className="relative mt-1 h-5">
              {dateLabels(days).map(({ index, text, wideOnly }) => (
                <span
                  key={index}
                  className={`absolute -translate-x-1/2 whitespace-nowrap ${wideOnly ? 'max-sm:hidden' : ''}`}
                  // Centered under its day, without leaving the plot at the ends.
                  style={{ left: `clamp(1.25rem, ${((index + 0.5) / days.length) * 100}%, calc(100% - 1.25rem))` }}
                >
                  {text}
                </span>
              ))}
            </div>
          </div>
        </div>
      </div>
    </div>
  )
}

interface DateLabel {
  index: number
  text: string
  wideOnly?: boolean
}

/** The start of each month in a long period; otherwise the ends and the middle, and every day of a week if it fits. */
function dateLabels(days: DayClicks[]): DateLabel[] {
  if (days.length >= LONG_PERIOD) {
    return days.flatMap(({ date }, index) => (date.endsWith('-01') ? [{ index, text: formatMonthYear(date) }] : []))
  }
  const last = days.length - 1
  const main = new Set([0, Math.floor(last / 2), last])
  return days.flatMap(({ date }, index) =>
    main.has(index) || days.length <= WEEK
      ? [{ index, text: formatDayMonth(date), wideOnly: !main.has(index) }]
      : [],
  )
}
