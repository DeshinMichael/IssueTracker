import {
  useActionData,
  useLoaderData,
  useNavigation,
  useRevalidator,
} from 'react-router-dom'
import { Layout } from '../../components/layout/Layout'
import { Status } from '../../components/feedback/Status'
import { InvitationCard, InvitationReplyForm } from './InvitationCard'
import type {
  invitationsLoader,
  replyInvitationAction,
} from './invitationsRoute'

export function InvitationsPage() {
  const result = useLoaderData<typeof invitationsLoader>()
  const action = useActionData<typeof replyInvitationAction>()
  const pending = useNavigation().state !== 'idle'
  const { revalidate } = useRevalidator()

  return (
    <Layout page="Приглашения">
      <div className="people-heading">
        <h1>Приглашения</h1>
      </div>
      {action?.error && !pending && (
        <p className="error people-feedback" role="alert">
          {action.error}
        </p>
      )}
      {action?.success && !pending && (
        <p className="people-feedback" role="status">
          {action.success}
        </p>
      )}
      {result.status === 'error' ? (
        <Status message={result.message} retry={() => void revalidate()} />
      ) : result.items.length === 0 ? (
        <p className="muted">У вас нет активных приглашений.</p>
      ) : (
        <div className="incoming-invitations">
          {result.items.map((item) => (
            <InvitationCard
              key={item.id}
              project={item.project.name}
              role={item.role.name}
              invitedBy={item.invitedBy.name}
            >
              <InvitationReplyForm id={item.id} pending={pending} />
            </InvitationCard>
          ))}
        </div>
      )}
    </Layout>
  )
}
