import { useCallback, useState, type ReactNode } from 'react'
import { Navigate, useLocation } from 'react-router-dom'
import { activityPageSize, type ActivityPageData } from '../../api/history'
import { ApiError } from '../../api/request'
import { loginPathFor } from '../../app/paths'
import { Status } from '../../components/feedback/Status'
import { useResource } from '../../hooks/useResource'

export function ActivityError({
  error,
  retry,
}: {
  error: unknown
  retry: () => void
}) {
  const location = useLocation()
  if (error instanceof ApiError) {
    if (error.status === 401)
      return <Navigate to={loginPathFor(location, true)} replace />
    if (error.status === 403 || error.status === 404)
      return (
        <p className="error" role="alert">
          {error.message}
        </p>
      )
  }
  return (
    <Status
      message={
        error instanceof Error ? error.message : 'Не удалось загрузить данные.'
      }
      retry={retry}
    />
  )
}

export function PagedActivity<T>({
  loadPage,
  loading,
  empty,
  children,
}: {
  loadPage: (
    offset: number,
    signal: AbortSignal,
  ) => Promise<ActivityPageData<T>>
  loading: string
  empty: string
  children: (page: ActivityPageData<T>) => ReactNode
}) {
  const [offset, setOffset] = useState(0)
  const load = useCallback(
    (signal: AbortSignal) => loadPage(offset, signal),
    [loadPage, offset],
  )
  const { result, retry } = useResource(load)
  const page = result.status === 'ready' ? result.data : undefined
  const canAdvance = Boolean(
    page?.items.length && offset + activityPageSize < page.total,
  )

  return (
    <>
      {result.status === 'loading' && <Status message={loading} />}
      {result.status === 'error' && (
        <ActivityError error={result.error} retry={retry} />
      )}
      {page &&
        (page.items.length ? (
          children(page)
        ) : (
          <p className="muted" role="status">
            {empty}
          </p>
        ))}
      {(offset > 0 || canAdvance) && (
        <nav className="activity-pagination" aria-label="Страницы">
          <button
            type="button"
            className="secondary"
            disabled={!offset || result.status === 'loading'}
            onClick={() => setOffset(offset - activityPageSize)}
          >
            Назад
          </button>
          <span className="muted" aria-live="polite">
            Страница {1 + offset / activityPageSize}
          </span>
          <button
            type="button"
            className="secondary"
            disabled={!canAdvance}
            onClick={() => setOffset(offset + activityPageSize)}
          >
            Далее
          </button>
        </nav>
      )}
    </>
  )
}
