import { replace, type ActionFunctionArgs } from 'react-router-dom'
import { logout } from '../api/auth'
import { ApiError } from '../api/request'
import { loginPath } from './paths'

export async function logoutAction({ request }: ActionFunctionArgs) {
  try {
    await logout(request.signal)
    return replace(loginPath)
  } catch (error) {
    if (request.signal.aborted) throw error
    if (error instanceof ApiError && error.status === 401)
      return replace(loginPath)
    return {
      message: error instanceof ApiError ? error.message : 'Не удалось выйти.',
    }
  }
}
