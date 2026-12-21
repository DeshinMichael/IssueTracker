import {
  Link,
  useActionData,
  useLoaderData,
  useLocation,
  useNavigation,
} from 'react-router-dom'
import { invitationStatus } from '../../api/invitations'
import { boardPath, loginPathFor, projectsPath } from '../../app/paths'
import { InvitationCard, InvitationReplyForm } from './InvitationCard'
import type {
  invitationPreviewLoader,
  replyInvitationAction,
} from './invitationsRoute'

export function InvitationPreviewPage() {
  const result = useLoaderData<typeof invitationPreviewLoader>()
  const action = useActionData<typeof replyInvitationAction>()
  const pending = useNavigation().state !== 'idle'
  const location = useLocation()

  return (
    <main className="invitation-preview" aria-label="Приглашение в проект">
      <div>
        {result.status === 'error' ? (
          <section className="panel people-panel">
            <h1>Приглашение в проект</h1>
            <p className="error" role="alert">
              {result.message}
            </p>
          </section>
        ) : (
          <InvitationCard
            project={result.item.project.name}
            role={result.item.role.name}
          >
            {action?.error && !pending && (
              <p className="error" role="alert">
                {action.error}
              </p>
            )}
            {result.item.status === 'PENDING' ? (
              result.signedIn ? (
                <InvitationReplyForm pending={pending} />
              ) : (
                <Link className="primary" to={loginPathFor(location)}>
                  Войти и ответить
                </Link>
              )
            ) : (
              <>
                <span
                  className="people-invitation-status"
                  data-status={result.item.status}
                  role="status"
                >
                  {invitationStatus[result.item.status]}
                </span>
                {result.item.status === 'ACCEPTED' ? (
                  <Link
                    className="primary"
                    to={boardPath(result.item.project.id)}
                  >
                    Открыть проект
                  </Link>
                ) : (
                  <Link className="secondary" to={projectsPath}>
                    К проектам
                  </Link>
                )}
              </>
            )}
          </InvitationCard>
        )}
      </div>
    </main>
  )
}
