import { replace, type LoaderFunctionArgs } from 'react-router-dom'
import { getCurrentUser } from '../api/auth'
import { ApiError } from '../api/request'
import { loginPathFor } from './paths'

export async function requireSession({ request }: LoaderFunctionArgs) {
  try {
    await getCurrentUser(request.signal)
    return null
  } catch (error) {
    if (error instanceof ApiError && error.status === 401)
      return replace(loginPathFor(new URL(request.url)))
    throw error
  }
}
