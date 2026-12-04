import {
  Form,
  Link,
  useActionData,
  useLocation,
  useNavigation,
} from 'react-router-dom'
import { registerPath } from '../../app/paths'
import { AuthField } from '../../components/auth/AuthField'
import { AuthPanel } from '../../components/auth/AuthPanel'
import type { loginAction } from './loginAction'

export function LoginPage() {
  const error = useActionData<typeof loginAction>()
  const pending = useNavigation().state !== 'idle'
  const { search } = useLocation()
  const expired = new URLSearchParams(search).get('expired') === '1'

  return (
    <AuthPanel title="Вход">
      {expired && <p className="subtitle">Сеанс истёк. Войдите снова.</p>}
      <Form method="post" aria-busy={pending}>
        <fieldset className="form-fields" disabled={pending}>
          <AuthField
            name="email"
            label="Email"
            type="email"
            autoComplete="username"
            error={
              error?.fieldErrors.find((item) => item.field === 'email')?.message
            }
          />
          <AuthField
            name="password"
            label="Пароль"
            type="password"
            autoComplete="current-password"
            error={
              error?.fieldErrors.find((item) => item.field === 'password')
                ?.message
            }
          />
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
      <p className="auth-switch">
        <Link to={registerPath + search}>Создать аккаунт</Link>
      </p>
    </AuthPanel>
  )
}
