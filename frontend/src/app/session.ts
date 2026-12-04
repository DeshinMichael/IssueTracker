import { replace, type LoaderFunctionArgs } from 'react-router-dom'
import { getCurrentUser } from '../api/auth'
import { ApiError } from '../api/request'
import { loginPathFor } from './paths'

export const workspaceRouteId = 'workspace'

export async function requireSession({ request }: LoaderFunctionArgs) {
  try {
    return await getCurrentUser(request.signal)
  } catch (error) {
    if (error instanceof ApiError && error.status === 401)
      return replace(loginPathFor(new URL(request.url)))
    throw error
  }
}
