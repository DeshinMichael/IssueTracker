import { replace, type ActionFunctionArgs } from 'react-router-dom'
import { register } from '../../api/auth'
import { ApiError } from '../../api/request'
import { afterLoginPath } from '../../app/paths'

export async function registerAction({ request }: ActionFunctionArgs) {
  const form = await request.formData()
  const input = {
    name: String(form.get('name') ?? '').trim(),
    email: String(form.get('email') ?? '').trim(),
    password: String(form.get('password') ?? ''),
  }

  try {
    await register(input, request.signal)
    return replace(afterLoginPath(new URL(request.url)))
  } catch (error) {
    if (request.signal.aborted) throw error
    const fields: Partial<Record<keyof typeof input, string>> = {}
    if (error instanceof ApiError) {
      for (const { field, code, message } of error.fieldErrors) {
        if (field !== 'name' && field !== 'email' && field !== 'password')
          continue
        fields[field] =
          field === 'password' && code === 'TOO_SHORT'
            ? 'Используйте не менее 8 символов.'
            : message
      }
      if (error.code === 'EMAIL_ALREADY_EXISTS') {
        fields.email = 'Этот email уже зарегистрирован.'
        return { fields, message: 'Войдите или укажите другой email.' }
      }
      return { fields, message: error.message }
    }
    return { fields, message: 'Не удалось создать аккаунт.' }
  }
}
