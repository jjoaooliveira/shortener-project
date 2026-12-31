import { useQuery } from '@tanstack/react-query'
import { useRef } from 'react'

import { ApiError, toApiError } from '../../api/ApiError'
import { customerQueryOptions } from '../../api/customer'
import { ErrorNotice } from '../../components/ErrorNotice'
import { LoadingIndicator } from '../../components/LoadingIndicator'
import { PageHeader } from '../../components/PageHeader'
import { useLoadFailure } from '../../components/useLoadFailure'
import { ProfileForm } from './ProfileForm'

export function ProfilePage() {
  const query = useQuery(customerQueryOptions)
  const { data: customer, isFetching } = query
  const headingRef = useRef<HTMLHeadingElement>(null)
  const { failure, retry } = useLoadFailure(query, { focusAfterRetry: headingRef })

  return (
    <>
      <PageHeader title="Perfil" headingRef={headingRef} />
      {/* A failed update in the background keeps the data, and what is being typed, on the screen. */}
      {customer ? (
        <ProfileForm customer={customer} />
      ) : failure ? (
        <ErrorNotice error={explain(failure)} onRetry={retry} retrying={isFetching} />
      ) : (
        <LoadingIndicator label="Carregando seu perfil…" />
      )}
    </>
  )
}

/**
 * The API creates the customer on the first access, from the data of the token. A 400 means that data is not enough,
 * usually because there is no e-mail, and the API's own explanation is technical.
 */
function explain(error: Error): ApiError {
  const apiError = toApiError(error)
  if (apiError.status !== 400) {
    return apiError
  }
  return new ApiError('invalid', {
    status: 400,
    detail: apiError.detail,
    message:
      'Não foi possível criar seu perfil com os dados da sua conta. Confira se ela tem um e-mail cadastrado, ' +
      'saia e entre de novo.',
  })
}
