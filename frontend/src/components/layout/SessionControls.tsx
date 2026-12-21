import { useFetcher } from 'react-router-dom'
import type { logoutAction } from '../../app/logoutAction'
import { logoutPath } from '../../app/paths'

export function SessionControls() {
  const logout = useFetcher<typeof logoutAction>()
  const pending = logout.state !== 'idle'

  return (
    <div className="session-controls">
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
