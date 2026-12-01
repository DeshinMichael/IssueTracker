import { replace, type ActionFunctionArgs } from 'react-router-dom'
import { login } from '../../api/auth'
import { ApiError } from '../../api/request'
import { afterLoginPath } from '../../app/paths'

export async function loginAction({ request }: ActionFunctionArgs) {
  const form = await request.formData()
  const email = String(form.get('email') ?? '').trim()
  const password = String(form.get('password') ?? '')

  try {
    await login({ email, password }, request.signal)
    return replace(afterLoginPath(new URL(request.url)))
  } catch (error) {
    if (request.signal.aborted) throw error
    if (error instanceof ApiError) {
      return { message: error.message, fieldErrors: error.fieldErrors }
    }
    return { message: 'Не удалось войти. Попробуйте ещё раз.', fieldErrors: [] }
  }
}
