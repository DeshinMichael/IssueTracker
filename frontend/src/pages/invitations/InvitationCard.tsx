import type { ReactNode } from 'react'
import { Form } from 'react-router-dom'

export function InvitationCard({
  project,
  role,
  invitedBy,
  children,
}: {
  project: string
  role: string
  invitedBy?: string
  children: ReactNode
}) {
  return (
    <article className="panel invitation-card">
      <header>
        <span className="invitation-card-badge">Вас пригласили</span>
        <h2>{project}</h2>
        <p className="muted">
          {invitedBy
            ? invitedBy + ' приглашает вас в рабочее пространство IssueTracker.'
            : 'Приглашение в рабочее пространство IssueTracker.'}
        </p>
      </header>
      <dl>
        <dt>Назначенная роль</dt>
        <dd>
          <span className="invitation-card-role">{role}</span>
        </dd>
      </dl>
      <p className="muted">Вы получите доступ согласно разрешениям роли.</p>
      <div className="invitation-card-actions">{children}</div>
    </article>
  )
}

export function InvitationReplyForm({
  id,
  pending,
}: {
  id?: string
  pending: boolean
}) {
  return (
    <Form method="post" className="people-dialog-actions" aria-busy={pending}>
      {id && <input type="hidden" name="id" value={id} />}
      <button
        className="secondary"
        name="reply"
        value="decline"
        disabled={pending}
      >
        Отклонить
      </button>
      <button
        className="primary"
        name="reply"
        value="accept"
        disabled={pending}
      >
        Принять
      </button>
    </Form>
  )
}
