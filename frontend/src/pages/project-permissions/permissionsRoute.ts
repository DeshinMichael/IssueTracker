import {
  replace,
  type ActionFunctionArgs,
  type LoaderFunctionArgs,
} from 'react-router-dom'
import { getCurrentUser } from '../../api/auth'
import {
  createPermissionRole,
  deletePermissionRole,
  getPermissionMembers,
  getPermissionRoles,
  groupKeys,
  isPermissionRule,
  permissionGroups,
  permissionRuleKey,
  savePermissionGroup,
  scopesFor,
  updateProjectSettings,
  type PermissionGroup,
} from '../../api/projectPermissions'
import { getBoard } from '../../api/projects'
import { ApiError } from '../../api/request'
import { loginPathFor } from '../../app/paths'
import { validateProject } from '../create-project/validateProject'

export async function permissionsLoader({
  params,
  request,
}: LoaderFunctionArgs) {
  const projectId = params.id
  if (!projectId) throw new Response(null, { status: 404 })
  const { signal } = request
  try {
    const [board, roles, members, user] = await Promise.all([
      getBoard(projectId, signal),
      getPermissionRoles(projectId, signal),
      getPermissionMembers(projectId, signal),
      getCurrentUser(signal),
    ])
    const currentRole = roles.find(
      (role) =>
        role.id === members.find((member) => member.id === user.id)?.roleId,
    )
    if (!currentRole)
      throw new ApiError('Не удалось определить вашу роль в проекте.')
    return {
      status: 'ready' as const,
      board,
      roles,
      members,
      access: { role: currentRole, userId: user.id },
    }
  } catch (error) {
    if (signal.aborted) throw error
    if (error instanceof ApiError && error.status === 401)
      return replace(loginPathFor(new URL(request.url), true))
    return {
      status: 'error' as const,
      message:
        error instanceof Error ? error.message : 'Не удалось загрузить права.',
    }
  }
}

export async function permissionsAction({
  params,
  request,
}: ActionFunctionArgs) {
  const projectId = params.id
  if (!projectId) throw new Response(null, { status: 404 })
  const form = await request.formData()
  const intent = form.get('intent')
  if (intent === 'update-project') {
    const name = form.has('name') ? String(form.get('name')).trim() : undefined
    const description = form.has('description')
      ? String(form.get('description')).trim()
      : undefined
    const fields = validateProject(name ?? '_', description ?? '')
    if (fields.name || fields.description)
      return {
        intent: 'update-project' as const,
        error: fields.name || fields.description,
      }
    try {
      if (name !== undefined || description !== undefined) {
        await updateProjectSettings(
          projectId,
          {
            name,
            description: description === '' ? null : description,
          },
          request.signal,
        )
      }
      return {
        intent: 'update-project' as const,
        projectUpdated: true as const,
      }
    } catch (error) {
      if (request.signal.aborted) throw error
      if (error instanceof ApiError && error.status === 401)
        return replace(loginPathFor(new URL(request.url), true))
      return {
        intent: 'update-project' as const,
        error:
          error instanceof ApiError && error.status === 405
            ? 'Сервер пока не поддерживает изменение данных проекта.'
            : error instanceof Error
              ? error.message
              : 'Не удалось сохранить проект.',
      }
    }
  }
  if (intent === 'delete-role') {
    const roleId = String(form.get('roleId') ?? '')
    if (!roleId)
      return { intent: 'delete-role' as const, error: 'Выберите роль.' }
    try {
      await deletePermissionRole(projectId, roleId, request.signal)
      return { intent: 'delete-role' as const, roleDeleted: true as const }
    } catch (error) {
      if (request.signal.aborted) throw error
      if (error instanceof ApiError && error.status === 401)
        return replace(loginPathFor(new URL(request.url), true))
      return {
        intent: 'delete-role' as const,
        error:
          error instanceof ApiError && error.code === 'ROLE_IN_USE'
            ? 'Роль назначена участнику или указана в активном приглашении.'
            : error instanceof Error
              ? error.message
              : 'Не удалось удалить роль.',
      }
    }
  }
  if (intent === 'create-role') {
    const name = String(form.get('name') ?? '').trim()
    const description = String(form.get('description') ?? '').trim()
    if (!name || [...name].length > 60 || [...description].length > 500) {
      return {
        intent: 'create-role' as const,
        error: 'Проверьте название и описание роли.',
      }
    }
    try {
      const role = await createPermissionRole(
        projectId,
        name,
        description,
        request.signal,
      )
      return { intent: 'create-role' as const, createdRoleId: role.id }
    } catch (error) {
      if (request.signal.aborted) throw error
      if (error instanceof ApiError && error.status === 401)
        return replace(loginPathFor(new URL(request.url), true))
      return {
        intent: 'create-role' as const,
        error:
          error instanceof Error ? error.message : 'Не удалось создать роль.',
      }
    }
  }
  const roleId = String(form.get('roleId') ?? '')
  const group = String(form.get('group') ?? '') as PermissionGroup
  if (!roleId || !groupKeys.includes(group))
    return { error: 'Выберите роль и группу прав.' }

  try {
    const rules: unknown = JSON.parse(String(form.get('rules')))
    if (
      !Array.isArray(rules) ||
      !rules.every(isPermissionRule) ||
      rules.some(
        (rule) =>
          !permissionGroups[group].actions.some(
            (action) => action === rule.action,
          ) ||
          !scopesFor(rule.action).includes(rule.scopeType) ||
          new Set(rule.userRestrictions).size !== rule.userRestrictions.length,
      ) ||
      new Set(rules.map(permissionRuleKey)).size !== rules.length
    )
      return {
        roleId,
        group,
        error: 'Проверьте действия, области и повторяющиеся правила.',
      }
    await savePermissionGroup(projectId, roleId, group, rules, request.signal)
    return { success: 'Разрешения сохранены.', roleId, group }
  } catch (error) {
    if (request.signal.aborted) throw error
    if (error instanceof ApiError && error.status === 401)
      return replace(loginPathFor(new URL(request.url), true))
    return {
      roleId,
      group,
      error:
        error instanceof SyntaxError
          ? 'Не удалось прочитать правила.'
          : error instanceof Error
            ? error.message
            : 'Не удалось сохранить разрешения.',
    }
  }
}
