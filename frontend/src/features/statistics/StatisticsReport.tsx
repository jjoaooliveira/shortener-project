import type { Statistics } from '../../api/client'
import { EmptyState } from '../../components/EmptyState'
import { Breakdown } from './Breakdown'
import { DailyChart } from './DailyChart'
import { DailyTable } from './DailyTable'
import { formatFullDate } from './dates'
import { formatNumber } from './numbers'

type Browser = Statistics['browsers'][number]['browser']
type DeviceType = Statistics['devices'][number]['deviceType']

const browserLabels: Record<Browser, string> = {
  CHROME: 'Chrome',
  EDGE: 'Edge',
  FIREFOX: 'Firefox',
  SAFARI: 'Safari',
  OPERA: 'Opera',
  SAMSUNG_INTERNET: 'Samsung Internet',
  OTHER: 'Outros',
}

const deviceLabels: Record<DeviceType, string> = {
  DESKTOP: 'Computador',
  MOBILE: 'Celular',
  TABLET: 'Tablet',
  OTHER: 'Outros',
}

export function StatisticsReport({ statistics }: { statistics: Statistics }) {
  const { from, to, timeZone, total, days, browsers, devices } = statistics

  return (
    <>
      <section aria-labelledby="total-heading" className="rounded-lg border border-line bg-white p-4">
        <h2 id="total-heading" className="font-medium text-muted">
          Total de cliques
        </h2>
        <p className="text-5xl font-semibold">{formatNumber(total)}</p>
        <p className="mt-2 text-sm text-muted">
          De {formatFullDate(from)} a {formatFullDate(to)}, no fuso horário{' '}
          <span className="wrap-anywhere">{timeZone}</span>.
        </p>
        <BotNote statistics={statistics} />
      </section>

      {total === 0 ? (
        <div className="mt-4">
          <EmptyState
            title="Nenhum clique no período"
            description="Escolha um período maior ou compartilhe o link para receber visitas."
          />
        </div>
      ) : (
        <>
          <section aria-labelledby="days-heading" className="mt-4 rounded-lg border border-line bg-white p-4">
            <h2 id="days-heading" className="mb-1 text-lg font-semibold">
              Cliques por dia
            </h2>
            {/* A new period starts over, while a refetch of the same one keeps the chosen day. */}
            <DailyChart key={`${from} ${to}`} days={days} />
            <div className="mt-2">
              <DailyTable days={days} />
            </div>
          </section>
          <div className="mt-4 grid items-start gap-4 md:grid-cols-3">
            <Breakdown title="Origens" items={referrerItems(statistics)} total={total} />
            <Breakdown
              title="Navegadores"
              items={browsers.map(({ browser, clicks }) => ({ label: browserLabels[browser], clicks }))}
              total={total}
            />
            <Breakdown
              title="Dispositivos"
              items={devices.map(({ deviceType, clicks }) => ({ label: deviceLabels[deviceType], clicks }))}
              total={total}
            />
          </div>
        </>
      )}
    </>
  )
}

function BotNote({ statistics: { botClicks, includeBots } }: { statistics: Statistics }) {
  if (botClicks === 0) {
    return null
  }
  const count = `${formatNumber(botClicks)} ${botClicks === 1 ? 'acesso' : 'acessos'} de bots`
  return (
    <p className="mt-1 text-sm text-muted">
      {includeBots ? `Inclui ${count}.` : `Sem contar ${count} no período.`}
    </p>
  )
}

/** The API sends only the largest ones: the rest is what is missing from the total. */
function referrerItems({ referrers, total }: Statistics) {
  const items = referrers.map(({ host, clicks }) => ({ label: host ?? 'Acesso direto', clicks }))
  const others = total - items.reduce((sum, { clicks }) => sum + clicks, 0)
  return others > 0 ? [...items, { label: 'Outras origens', clicks: others }] : items
}
