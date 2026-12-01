import {
  Form,
  Link,
  useActionData,
  useLocation,
  useNavigation,
} from 'react-router-dom'
import { loginPath } from '../../app/paths'
import { AuthField } from '../../components/auth/AuthField'
import { AuthPanel } from '../../components/auth/AuthPanel'
import type { registerAction } from './registerAction'

export function RegisterPage() {
  const result = useActionData<typeof registerAction>()
  const pending = useNavigation().state !== 'idle'
  const { search } = useLocation()

  return (
    <AuthPanel title="Регистрация">
      <Form method="post" aria-busy={pending}>
        <fieldset className="form-fields" disabled={pending}>
          <AuthField
            name="name"
            label="Имя"
            autoComplete="name"
            error={result?.fields.name}
          />
          <AuthField
            name="email"
            label="Email"
            type="email"
            autoComplete="email"
            error={result?.fields.email}
          />
          <AuthField
            name="password"
            label="Пароль"
            type="password"
            autoComplete="new-password"
            hint="От 8 до 128 символов."
            error={result?.fields.password}
          />
        </fieldset>
        {result && !pending && (
          <p className="error auth-error" role="alert">
            {result.message}
          </p>
        )}
        <button type="submit" className="primary" disabled={pending}>
          {pending ? 'Создаём аккаунт…' : 'Зарегистрироваться'}
        </button>
      </Form>
      <p className="auth-switch">
        <Link to={loginPath + search}>Войти в аккаунт</Link>
      </p>
    </AuthPanel>
  )
}
