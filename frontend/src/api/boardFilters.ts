import { ApiError, isRecord, requestJson } from './request'
import type { Assignee } from './tasks'

export async function getBoardFilterOptions(
  projectId: string,
  signal: AbortSignal,
) {
  const projectPath = '/api/projects/' + encodeURIComponent(projectId)
  const [members, tags] = await Promise.all([
    requestJson(projectPath + '/members', { signal }),
    requestJson(projectPath + '/tags', { signal }),
  ])
  if (!isRecord(members) || !Array.isArray(members.items))
    throw new ApiError('Не удалось прочитать список участников.')
  if (!isRecord(tags) || !Array.isArray(tags.items))
    throw new ApiError('Не удалось прочитать каталог тегов.')

  const assignees: Assignee[] = members.items.map((item: unknown) => {
    const user = isRecord(item) ? item.user : null
    if (
      !isRecord(user) ||
      typeof user.id !== 'string' ||
      typeof user.name !== 'string'
    )
      throw new ApiError('Не удалось прочитать список участников.')
    return { id: user.id, name: user.name }
  })
  const tagNames: string[] = tags.items.map((item: unknown) => {
    if (!isRecord(item) || typeof item.name !== 'string')
      throw new ApiError('Не удалось прочитать каталог тегов.')
    return item.name
  })
  return { assignees, tagNames }
}
