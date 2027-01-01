import { useQuery } from '@tanstack/react-query'
import { useRef } from 'react'
import { useLocation, useParams, useSearchParams } from 'react-router'

import { toApiError } from '../../api/ApiError'
import type { ShortLink } from '../../api/client'
import { ButtonLink } from '../../components/ButtonLink'
import { EmptyState } from '../../components/EmptyState'
import { ErrorNotice } from '../../components/ErrorNotice'
import { ExternalLink } from '../../components/ExternalLink'
import { LoadingIndicator } from '../../components/LoadingIndicator'
import { PageHeader } from '../../components/PageHeader'
import { useLoadFailure } from '../../components/useLoadFailure'
import { linkQueryOptions } from '../links/linksApi'
import { browserTimeZone } from './dates'
import { filtersSearch, parsePeriod } from './period'
import { statisticsQueryOptions } from './statisticsApi'
import { StatisticsFilterBar } from './StatisticsFilterBar'
import { StatisticsReport } from './StatisticsReport'

const TITLE = 'Estatísticas do link'

export function StatisticsPage() {
  const id = parseId(useParams().id)
  // The key starts over for another link, so that nothing of the previous one stays on the screen.
  return id === undefined ? <LinkNotFound /> : <LinkStatistics key={id} id={id} />
}

function LinkStatistics({ id }: { id: number }) {
  const [searchParams, setSearchParams] = useSearchParams()
  const location = useLocation()
  const period = parsePeriod(searchParams.get('period'))
  const includeBots = searchParams.get('bots') === 'true'
  const filters = { period, includeBots, timeZone: browserTimeZone() }
  const headingRef = useRef<HTMLHeadingElement>(null)

  const linkQuery = useQuery(linkQueryOptions(id))
  const statisticsQuery = useQuery(statisticsQueryOptions(id, filters))
  const linkLoad = useLoadFailure(linkQuery, { focusAfterRetry: headingRef })
  const statisticsLoad = useLoadFailure(statisticsQuery, {
    focusAfterRetry: headingRef,
    scope: filtersSearch(period, includeBots),
  })
  // One notice is enough: what fails for one usually fails for the other.
  const failure = statisticsLoad.failure ?? linkLoad.failure

  // Also with data in the cache: the link may have been deleted since.
  if ([linkLoad.failure, statisticsLoad.failure].some((error) => error && toApiError(error).kind === 'not-found')) {
    return <LinkNotFound />
  }

  function retry() {
    if (linkLoad.failure) {
      linkLoad.retry()
    }
    if (statisticsLoad.failure) {
      statisticsLoad.retry()
    }
  }

  const { data: statistics, isPlaceholderData } = statisticsQuery

  return (
    <>
      <PageHeader title={TITLE} headingRef={headingRef} action={<BackToLinks />} />
      {linkQuery.data && <LinkSummary link={linkQuery.data} />}
      <StatisticsFilterBar
        period={period}
        includeBots={includeBots}
        onChange={(newPeriod, newIncludeBots) =>
          // The state has the way back to the list.
          setSearchParams(filtersSearch(newPeriod, newIncludeBots), { replace: true, state: location.state as unknown })
        }
      />
      {failure && (
        <ErrorNotice
          error={failure}
          onRetry={retry}
          retrying={linkQuery.isFetching || statisticsQuery.isFetching}
          className="mb-4"
        />
      )}
      {/* After a failure, the numbers of the previous period would pass for the ones of this. */}
      {statistics && !(isPlaceholderData && statisticsLoad.failure) ? (
        <div aria-busy={isPlaceholderData} className={isPlaceholderData ? 'opacity-60' : undefined}>
          <StatisticsReport statistics={statistics} />
        </div>
      ) : (
        !statisticsLoad.failure && <LoadingIndicator label="Carregando as estatísticas…" />
      )}
    </>
  )
}

function LinkSummary({ link }: { link: ShortLink }) {
  const shortUrl = link._links.short?.href
  return (
    <section aria-label="Link" className="mb-6">
      <h2 className="text-lg font-semibold wrap-anywhere">{link.title ?? link.code}</h2>
      {shortUrl && (
        <p className="mt-1 font-semibold">
          <ExternalLink href={shortUrl} className="text-accent" />
        </p>
      )}
      <p className="mt-1">
        <span className="text-muted">Destino: </span>
        <ExternalLink href={link.address} />
      </p>
    </section>
  )
}

function LinkNotFound() {
  return (
    <>
      <PageHeader title={TITLE} />
      <EmptyState
        title="Link não encontrado"
        description="O endereço pode estar errado ou o link foi excluído."
        action={<BackToLinks />}
      />
    </>
  )
}

/** To the page and the search the person came from, when it was from the list. */
function BackToLinks() {
  const state = useLocation().state as { listSearch?: unknown } | null
  const search = typeof state?.listSearch === 'string' ? state.listSearch : ''
  return (
    <ButtonLink variant="secondary" to={{ pathname: '/', search }}>
      Voltar aos links
    </ButtonLink>
  )
}

function parseId(value: string | undefined): number | undefined {
  const id = value && /^[1-9]\d*$/.test(value) ? Number(value) : undefined
  return id !== undefined && Number.isSafeInteger(id) ? id : undefined
}
