import { CircleAlert } from 'lucide-react'
import { useEffect, useId, useRef, useState } from 'react'
import { useFetcher } from 'react-router-dom'
import type { RemovalError } from '../../pages/project-removal/removalActions'

type Props = {
  action?: string
  button: string
  title: string
  warningTitle: string
  warning: string
  description?: string
  memberId?: string
  projectName?: string
  triggerClassName?: string
}

export function ConfirmRemoval({
  triggerClassName = 'secondary removal-button',
  ...props
}: Props) {
  const [open, setOpen] = useState(false)
  return (
    <>
      <button
        type="button"
        className={triggerClassName}
        onClick={() => setOpen(true)}
      >
        {props.button}
      </button>
      {open && <RemovalDialog {...props} close={() => setOpen(false)} />}
    </>
  )
}

function RemovalDialog({
  action,
  button,
  title,
  description,
  warningTitle,
  warning,
  memberId,
  projectName,
  close,
}: Props & { close: () => void }) {
  const dialog = useRef<HTMLDialogElement>(null)
  const titleId = useId()
  const descriptionId = useId()
  const errorId = useId()
  const [name, setName] = useState('')
  const { Form, data, state } = useFetcher<RemovalError>()
  const pending = state !== 'idle'
  const expectedName = data?.expectedName ?? projectName
  const mismatch = expectedName !== undefined && name !== expectedName
  const showMismatch =
    mismatch && (name.length > 0 || data?.expectedName !== undefined)
  const serverError =
    !pending && data?.expectedName === undefined && data?.error

  useEffect(() => {
    const element = dialog.current
    element?.showModal()
    return () => element?.close()
  }, [])

  function dismiss() {
    if (pending) return
    dialog.current?.close()
    close()
  }

  return (
    <dialog
      className="panel removal-dialog"
      ref={dialog}
      aria-labelledby={titleId}
      aria-describedby={descriptionId}
      onCancel={(event) => {
        event.preventDefault()
        dismiss()
      }}
    >
      <header>
        <h2 id={titleId}>{title}</h2>
        {description && <p className="muted">{description}</p>}
      </header>
      <div
        className="removal-warning"
        data-severe={memberId === undefined}
        id={descriptionId}
      >
        <CircleAlert size={20} aria-hidden="true" />
        <div>
          <strong>{warningTitle}</strong>
          <p>{warning}</p>
        </div>
      </div>
      <Form
        action={action}
        method="post"
        aria-busy={pending}
        onSubmit={(event) => {
          if (pending || mismatch) event.preventDefault()
        }}
      >
        {memberId && <input type="hidden" name="memberId" value={memberId} />}
        {expectedName !== undefined && (
          <>
            <div className="removal-confirmation-name">
              <p>Для подтверждения введите название проекта</p>
              <strong>{expectedName}</strong>
            </div>
            <label className="removal-field">
              Название проекта
              <input
                autoFocus
                name="confirmationName"
                value={name}
                onChange={(event) => setName(event.target.value)}
                readOnly={pending}
                autoComplete="off"
                autoCapitalize="none"
                spellCheck={false}
                aria-invalid={showMismatch}
                aria-describedby={showMismatch ? errorId : undefined}
              />
              {showMismatch && (
                <span className="error" id={errorId}>
                  Название не совпадает
                </span>
              )}
            </label>
          </>
        )}
        {serverError && (
          <p className="error" role="alert">
            {serverError}
          </p>
        )}
        <div className="removal-actions">
          <button
            type="button"
            className="secondary"
            autoFocus={expectedName === undefined}
            disabled={pending}
            onClick={dismiss}
          >
            Отмена
          </button>
          <button
            type="submit"
            className="secondary removal-button"
            disabled={pending || mismatch}
          >
            {pending ? 'Выполняем…' : button}
          </button>
        </div>
      </Form>
    </dialog>
  )
}
