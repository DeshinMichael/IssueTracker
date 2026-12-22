import { useEffect, useRef, useState } from 'react'
import { useFetcher } from 'react-router-dom'
import type { ProjectMember, ProjectRole } from '../../api/projectPeople'
import type { projectPeopleAction } from './projectPeopleRoute'

export type PeopleDialogMode =
  | { kind: 'invite' }
  | { kind: 'create-role' }
  | { kind: 'assign-role'; member: ProjectMember }

export function PeopleDialog({
  mode,
  roles,
  onClose,
  onSuccess,
}: {
  mode: PeopleDialogMode
  roles: ProjectRole[]
  onClose: () => void
  onSuccess: (message: string) => void
}) {
  const { Form, data, state } = useFetcher<typeof projectPeopleAction>()
  const dialog = useRef<HTMLDialogElement>(null)
  const [email, setEmail] = useState('')
  const pending = state !== 'idle'
  const invite = mode.kind === 'invite'
  const defaultInviteRole = invite
    ? roles.find(({ name }) => name === 'Участник')
    : undefined
  const emailError =
    invite && data?.emailError?.email === email.trim().toLowerCase()
      ? data.emailError.message
      : undefined
  const title = invite
    ? 'Пригласить участника'
    : mode.kind === 'create-role'
      ? 'Создать роль'
      : 'Изменить роль'
  const submitLabel = invite
    ? 'Пригласить'
    : mode.kind === 'create-role'
      ? 'Создать роль'
      : 'Назначить'

  useEffect(() => {
    const element = dialog.current
    element?.showModal()
    return () => element?.close()
  }, [])

  useEffect(() => {
    if (!pending && data?.success) onSuccess(data.success)
  }, [data, onSuccess, pending])

  return (
    <dialog
      ref={dialog}
      className="panel people-dialog"
      data-mode={mode.kind}
      aria-labelledby="people-dialog-title"
      onCancel={(event) => {
        event.preventDefault()
        if (!pending) onClose()
      }}
    >
      <header>
        <h2 id="people-dialog-title">{title}</h2>
        {invite && (
          <p className="muted">
            Укажите email зарегистрированного пользователя.
          </p>
        )}
        {mode.kind === 'assign-role' && (
          <p className="muted">{mode.member.user.name}</p>
        )}
      </header>
      <Form method="post" className="people-form" aria-busy={pending}>
        <input type="hidden" name="intent" value={mode.kind} />
        {invite && (
          <label>
            Идентификатор пользователя
            <input
              type="email"
              name="email"
              autoComplete="email"
              placeholder="name@example.com"
              required
              autoFocus
              maxLength={254}
              disabled={pending}
              value={email}
              onChange={(event) => setEmail(event.target.value)}
              aria-invalid={Boolean(emailError)}
              aria-describedby={emailError ? 'invite-email-error' : undefined}
            />
            {emailError && (
              <span id="invite-email-error" className="error" role="alert">
                {emailError}
              </span>
            )}
          </label>
        )}
        {mode.kind === 'assign-role' && (
          <input type="hidden" name="userId" value={mode.member.user.id} />
        )}
        {mode.kind === 'create-role' ? (
          <>
            <label>
              Название роли
              <input
                name="name"
                required
                autoFocus
                maxLength={60}
                disabled={pending}
              />
            </label>
            <label>
              Описание роли
              <textarea
                name="description"
                rows={3}
                maxLength={500}
                disabled={pending}
              />
            </label>
          </>
        ) : (
          <label>
            Роль в проекте
            <select
              name="roleId"
              defaultValue={
                mode.kind === 'assign-role' ? mode.member.role.id : ''
              }
              disabled={pending}
            >
              {invite && !defaultInviteRole && (
                <option value="">Участник</option>
              )}
              {roles.map((role) => (
                <option
                  key={role.id}
                  value={role.id === defaultInviteRole?.id ? '' : role.id}
                >
                  {role.name}
                </option>
              ))}
            </select>
          </label>
        )}
        {!pending && data?.error && !data.emailError && (
          <p className="error" role="alert">
            {data.error}
          </p>
        )}
        <div className="people-dialog-actions">
          <button
            type="button"
            className="secondary"
            disabled={pending}
            onClick={onClose}
          >
            Отмена
          </button>
          <button
            type="submit"
            className="primary"
            disabled={
              pending || Boolean(emailError) || (invite && !email.trim())
            }
          >
            {submitLabel}
          </button>
        </div>
      </Form>
    </dialog>
  )
}
