import { useRevalidator, useRouteError } from 'react-router-dom'
import { Status } from './Status'

export function SessionError() {
  const error = useRouteError()
  const { revalidate } = useRevalidator()

  return (
    <main className="session-feedback">
      <Status
        message={
          error instanceof Error ? error.message : 'Не удалось проверить сеанс.'
        }
        retry={() => void revalidate()}
      />
    </main>
  )
}
