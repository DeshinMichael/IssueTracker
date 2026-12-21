import {
  replace,
  type ActionFunctionArgs,
  type LoaderFunctionArgs,
} from 'react-router-dom'
import { getCurrentUser } from '../../api/auth'
import {
  getIncomingInvitations,
  getInvitation,
  replyToInvitation,
} from '../../api/invitations'
import { ApiError } from '../../api/request'
import { boardPath, loginPathFor } from '../../app/paths'

export async function invitationsLoader({ request }: LoaderFunctionArgs) {
  try {
    return {
      status: 'ready' as const,
      items: await getIncomingInvitations(request.signal),
    }
  } catch (error) {
    if (request.signal.aborted) throw error
    if (error instanceof ApiError && error.status === 401)
      return replace(loginPathFor(new URL(request.url), true))
    return {
      status: 'error' as const,
      message:
        error instanceof Error
          ? error.message
          : 'Не удалось загрузить приглашения.',
    }
  }
}

export async function invitationPreviewLoader({
  params,
  request,
}: LoaderFunctionArgs) {
  if (!params.token) throw new Response(null, { status: 404 })
  try {
    const [item, signedIn] = await Promise.all([
      getInvitation(params.token, request.signal),
      getCurrentUser(request.signal).then(
        () => true,
        (error: unknown) => {
          if (error instanceof ApiError && error.status === 401) return false
          throw error
        },
      ),
    ])
    return { status: 'ready' as const, item, signedIn }
  } catch (error) {
    if (request.signal.aborted) throw error
    return {
      status: 'error' as const,
      message:
        error instanceof Error
          ? error.message
          : 'Не удалось загрузить приглашение.',
    }
  }
}

export async function replyInvitationAction({
  params,
  request,
}: ActionFunctionArgs) {
  const form = await request.formData()
  const reply = form.get('reply')
  const id = String(form.get('id') ?? '')
  if (!params.token && !id) return { error: 'Приглашение не выбрано.' }
  if (reply !== 'accept' && reply !== 'decline')
    return { error: 'Ответ не выбран.' }
  try {
    const projectId = await replyToInvitation(
      params.token ? { token: params.token } : { id },
      reply,
      request.signal,
    )
    return projectId
      ? replace(boardPath(projectId))
      : { success: 'Приглашение отклонено.' }
  } catch (error) {
    if (request.signal.aborted) throw error
    if (error instanceof ApiError && error.status === 401)
      return replace(loginPathFor(new URL(request.url), true))
    return {
      error:
        error instanceof Error
          ? error.message
          : 'Не удалось ответить на приглашение.',
    }
  }
}
