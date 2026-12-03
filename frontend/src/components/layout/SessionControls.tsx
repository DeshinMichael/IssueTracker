import { UserRound } from 'lucide-react'
import { useFetcher, useRouteLoaderData } from 'react-router-dom'
import type { logoutAction } from '../../app/logoutAction'
import { logoutPath } from '../../app/paths'
import { workspaceRouteId, type requireSession } from '../../app/session'

export function SessionControls() {
  const user = useRouteLoaderData<typeof requireSession>(workspaceRouteId)
  const logout = useFetcher<typeof logoutAction>()
  const pending = logout.state !== 'idle'

  return (
    <div className="session-controls">
      <span
        className="avatar"
        role="img"
        title={user?.name}
        aria-label={user?.name ?? 'Пользователь'}
      >
        <UserRound size={17} aria-hidden="true" />
      </span>
      <logout.Form method="post" action={logoutPath} aria-busy={pending}>
        <button type="submit" className="secondary" disabled={pending}>
          {pending ? 'Выходим…' : 'Выйти'}
        </button>
      </logout.Form>
      {logout.data && !pending && (
        <p className="error session-control-error" role="alert">
          {logout.data.message}
        </p>
      )}
    </div>
  )
}
