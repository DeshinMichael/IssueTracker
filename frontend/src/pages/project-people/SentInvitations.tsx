import { Form } from 'react-router-dom'
import { deliveryStatus, invitationStatus } from '../../api/invitations'
import { Status } from '../../components/feedback/Status'
import type { projectPeopleLoader } from './projectPeopleRoute'

type Ready = Extract<
  Awaited<ReturnType<typeof projectPeopleLoader>>,
  { status: 'ready' }
>

export function SentInvitations({
  result,
  pending,
  compact = false,
  retry,
}: {
  result: NonNullable<Ready['sent']>
  pending: boolean
  compact?: boolean
  retry: () => void
}) {
  return (
    <section className="people-sent" aria-labelledby="sent-title">
      <h2 id="sent-title">
        {compact ? 'Приглашения' : 'Отправленные приглашения'}
      </h2>
      <div className="panel people-panel">
        {result.status === 'error' ? (
          <Status message={result.message} retry={retry} />
        ) : result.items.length === 0 ? (
          <p className="muted">Приглашений пока нет.</p>
        ) : (
          <ul className="people-list">
            {(compact ? result.items.slice(0, 3) : result.items).map((item) => (
              <li key={item.id}>
                <div className="people-sent-row">
                  <strong title={item.email}>{item.email}</strong>
                  <span>{item.role.name}</span>
                  <div>
                    <span
                      className="people-invitation-status"
                      data-status={item.status}
                    >
                      {invitationStatus[item.status]}
                    </span>
                    {!compact && item.deliveryStatus !== 'SENT' && (
                      <p className="muted">
                        {deliveryStatus[item.deliveryStatus]}
                      </p>
                    )}
                  </div>
                </div>
                {!compact && item.status === 'PENDING' && (
                  <Form method="post" className="people-inline">
                    <input type="hidden" name="invitationId" value={item.id} />
                    <button
                      className="secondary"
                      name="intent"
                      value="resend"
                      disabled={pending}
                    >
                      Отправить снова
                    </button>
                    <button
                      className="secondary"
                      name="intent"
                      value="revoke"
                      disabled={pending}
                    >
                      Отозвать
                    </button>
                  </Form>
                )}
              </li>
            ))}
          </ul>
        )}
      </div>
    </section>
  )
}
