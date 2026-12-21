import {
  replace,
  type ActionFunctionArgs,
  type LoaderFunctionArgs,
} from 'react-router-dom'
import { getCurrentUser } from '../../api/auth'
import { getSentInvitations } from '../../api/invitations'
import {
  canManagePeople,
  getProjectMembers,
  getProjectRoles,
  peoplePath,
  updatePeople,
} from '../../api/projectPeople'
import { getBoard } from '../../api/projects'
import { ApiError } from '../../api/request'
import { loginPathFor } from '../../app/paths'

export async function projectPeopleLoader({
  params,
  request,
}: LoaderFunctionArgs) {
  const projectId = params.id
  if (!projectId) throw new Response(null, { status: 404 })
  const { signal } = request

  try {
    const [board, user, members, roles] = await Promise.all([
      getBoard(projectId, signal),
      getCurrentUser(signal),
      getProjectMembers(projectId, signal),
      getProjectRoles(projectId, signal),
    ])
    const can = (action: Parameters<typeof canManagePeople>[4]) =>
      canManagePeople(roles, members, projectId, user.id, action)
    const canInvite = can('INVITE_MEMBER')
    const sent = canInvite
      ? await getSentInvitations(projectId, signal).then(
          (items) => ({ status: 'ready' as const, items }),
          (error: unknown) => {
            if (
              signal.aborted ||
              (error instanceof ApiError && error.status === 401)
            )
              throw error
            return {
              status: 'error' as const,
              message:
                error instanceof Error
                  ? error.message
                  : 'Не удалось загрузить отправленные приглашения.',
            }
          },
        )
      : null
    return {
      status: 'ready' as const,
      projectId,
      project: board.project,
      members,
      roles,
      admin: members.some(
        (member) => member.user.id === user.id && member.role.hasAllPermissions,
      ),
      canCreateRole: can('CREATE_ROLE'),
      canAssignRole: can('MANAGE_PROJECT_PERMISSIONS'),
      canInvite,
      sent,
    }
  } catch (error) {
    if (signal.aborted) throw error
    if (error instanceof ApiError && error.status === 401)
      return replace(loginPathFor(new URL(request.url), true))
    return {
      status: 'error' as const,
      message:
        error instanceof Error
          ? error.message
          : 'Не удалось загрузить участников.',
    }
  }
}

export async function projectPeopleAction({
  params,
  request,
}: ActionFunctionArgs) {
  const projectId = params.id
  if (!projectId) throw new Response(null, { status: 404 })
  const form = await request.formData()
  const intent = form.get('intent')
  const base = peoplePath(projectId)
  const roleId = String(form.get('roleId') ?? '')
  const submitted = {
    name: String(form.get('name') ?? ''),
    description: String(form.get('description') ?? ''),
    email: String(form.get('email') ?? ''),
  }

  try {
    switch (intent) {
      case 'create-role': {
        const name = submitted.name.trim()
        const description = submitted.description.trim()
        if (!name || [...name].length > 60 || [...description].length > 500)
          return {
            error:
              'Укажите название роли до 60 символов и описание до 500 символов.',
          }
        await updatePeople(
          base + '/roles',
          'POST',
          { name, description: description || null },
          request.signal,
          201,
        )
        return { success: 'Роль создана.', completed: 'create-role' }
      }
      case 'assign-role': {
        const userId = String(form.get('userId') ?? '')
        if (!userId || !roleId) return { error: 'Выберите участника и роль.' }
        await updatePeople(
          base + '/members/' + encodeURIComponent(userId),
          'PATCH',
          { roleId },
          request.signal,
        )
        return { success: 'Роль участника изменена.' }
      }
      case 'invite': {
        const email = submitted.email.trim()
        if (!email || email.length > 254)
          return { error: 'Укажите корректный email участника.' }
        await updatePeople(
          base + '/invitations',
          'POST',
          { email, roleId: roleId || null },
          request.signal,
          201,
        )
        return { success: 'Приглашение создано.', completed: 'invite' }
      }
      case 'resend':
      case 'revoke': {
        const invitationId = String(form.get('invitationId') ?? '')
        if (!invitationId) return { error: 'Приглашение не выбрано.' }
        const invitationPath =
          base + '/invitations/' + encodeURIComponent(invitationId)
        if (intent === 'revoke') {
          await updatePeople(
            invitationPath,
            'DELETE',
            undefined,
            request.signal,
            204,
          )
          return { success: 'Приглашение отозвано.' }
        }
        await updatePeople(
          invitationPath + '/resend',
          'POST',
          undefined,
          request.signal,
        )
        return { success: 'Статус доставки обновлён.' }
      }
      default:
        return { error: 'Действие не поддерживается.' }
    }
  } catch (error) {
    if (request.signal.aborted) throw error
    if (error instanceof ApiError && error.status === 401)
      return replace(loginPathFor(new URL(request.url), true))
    if (
      intent === 'invite' &&
      error instanceof ApiError &&
      (error.code === 'USER_NOT_FOUND' ||
        error.code === 'INVITATION_ALREADY_EXISTS' ||
        error.code === 'MEMBER_ALREADY_EXISTS')
    ) {
      return {
        error: error.message,
        emailError: {
          email: submitted.email.trim().toLowerCase(),
          message:
            error.code === 'USER_NOT_FOUND'
              ? 'Незарегистрированный пользователь'
              : error.message,
        },
      }
    }
    return {
      error:
        error instanceof Error
          ? error.message
          : 'Не удалось сохранить изменение.',
    }
  }
}
