import { useId } from 'react'

export function AuthField({
  name,
  label,
  type = 'text',
  autoComplete,
  error,
  hint,
}: {
  name: string
  label: string
  type?: 'text' | 'email' | 'password'
  autoComplete: string
  error?: string
  hint?: string
}) {
  const id = useId()
  const message = error || hint

  return (
    <>
      <label htmlFor={id}>{label}</label>
      <input
        id={id}
        name={name}
        type={type}
        autoComplete={autoComplete}
        required
        aria-invalid={Boolean(error)}
        aria-describedby={message ? id + '-message' : undefined}
      />
      {message && (
        <small id={id + '-message'} className={error ? 'error' : 'muted'}>
          {message}
        </small>
      )}
    </>
  )
}
