import { useQuery } from '@tanstack/react-query'

import { ApiError, toApiError } from '../../api/ApiError'
import { customerQueryOptions } from '../../api/customer'
import { ErrorNotice } from '../../components/ErrorNotice'
import { LoadingIndicator } from '../../components/LoadingIndicator'
import { PageHeader } from '../../components/PageHeader'
import { ProfileForm } from './ProfileForm'

export function ProfilePage() {
  const { data: customer, error, isFetching, refetch } = useQuery(customerQueryOptions)

  return (
    <>
      <PageHeader title="Perfil" />
      {/* A failed update in the background keeps the data, and what is being typed, on the screen. */}
      {customer ? (
        <ProfileForm customer={customer} />
      ) : error ? (
        <ErrorNotice error={explain(error)} onRetry={() => void refetch()} retrying={isFetching} />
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
    detail:
      'Não foi possível criar seu perfil com os dados da sua conta. Confira se ela tem um e-mail cadastrado, ' +
      'saia e entre de novo.',
  })
}
