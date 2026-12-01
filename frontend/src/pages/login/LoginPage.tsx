import { Columns3 } from 'lucide-react'
import { Form, useActionData, useNavigation } from 'react-router-dom'
import type { loginAction } from './loginAction'

export function LoginPage() {
  const error = useActionData<typeof loginAction>()
  const pending = useNavigation().state !== 'idle'
  const emailError = error?.fieldErrors.find((item) => item.field === 'email')
  const passwordError = error?.fieldErrors.find(
    (item) => item.field === 'password',
  )

  return (
    <main className="auth-page">
      <section className="panel auth-panel" aria-labelledby="login-title">
        <div className="auth-brand">
          <span className="tile" aria-hidden="true">
            <Columns3 />
          </span>
          IssueTracker
        </div>
        <h1 id="login-title">Вход</h1>
        <Form method="post" aria-busy={pending}>
          <fieldset className="form-fields" disabled={pending}>
            <label htmlFor="login-email">Email</label>
            <input
              id="login-email"
              name="email"
              type="email"
              autoComplete="email"
              required
              aria-invalid={Boolean(emailError)}
              aria-describedby={emailError ? 'login-email-error' : undefined}
            />
            {emailError && (
              <small id="login-email-error" className="error">
                {emailError.message}
              </small>
            )}
            <label htmlFor="login-password">Пароль</label>
            <input
              id="login-password"
              name="password"
              type="password"
              autoComplete="current-password"
              required
              aria-invalid={Boolean(passwordError)}
              aria-describedby={
                passwordError ? 'login-password-error' : undefined
              }
            />
            {passwordError && (
              <small id="login-password-error" className="error">
                {passwordError.message}
              </small>
            )}
          </fieldset>
          {error && !pending && (
            <p className="error auth-error" role="alert">
              {error.message}
            </p>
          )}
          <button type="submit" className="primary" disabled={pending}>
            {pending ? 'Входим…' : 'Войти'}
          </button>
        </Form>
      </section>
    </main>
  )
}
