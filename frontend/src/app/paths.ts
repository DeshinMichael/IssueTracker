export const loginPath = '/login'
export const registerPath = '/register'
export const logoutPath = '/logout'
export const projectsPath = '/projects'
export const invitationsPath = '/invitations'

export function loginPathFor(
  url: Pick<URL, 'pathname' | 'search'>,
  expired = false,
) {
  const params = new URLSearchParams({ next: url.pathname + url.search })
  if (expired) params.set('expired', '1')
  return loginPath + '?' + params
}

export function afterLoginPath(url: URL) {
  const next = url.searchParams.get('next')
  if (!next?.startsWith('/')) return projectsPath

  let target: URL
  try {
    target = new URL(next, url.origin)
  } catch {
    return projectsPath
  }
  const { pathname, search, hash } = target
  if (target.origin !== url.origin) return projectsPath
  if (
    pathname === '/' ||
    pathname === invitationsPath ||
    pathname.startsWith(invitationsPath + '/') ||
    pathname === projectsPath ||
    pathname.startsWith(projectsPath + '/')
  )
    return pathname + search + hash
  return projectsPath
}

export const boardPath = (id: string) =>
  '/projects/' + encodeURIComponent(id) + '/board'

export const membersPath = (id: string) =>
  '/projects/' + encodeURIComponent(id) + '/members'

export const newTaskPath = (id: string) =>
  '/projects/' + encodeURIComponent(id) + '/tasks/new'

export const taskPath = (projectId: string, taskId: string) =>
  '/projects/' +
  encodeURIComponent(projectId) +
  '/tasks/' +
  encodeURIComponent(taskId)
export const projectUnavailablePath = '/projects?notice=project-unavailable'
export const projectSettingsPath = (id: string) =>
  '/projects/' + encodeURIComponent(id) + '/settings'
export const permissionsPath = (id: string) =>
  '/projects/' + encodeURIComponent(id) + '/permissions'
export const workflowPath = (id: string) =>
  '/projects/' + encodeURIComponent(id) + '/workflow'
export const projectHistoryPath = (id: string) =>
  '/projects/' + encodeURIComponent(id) + '/history'
export const memberActivityPath = (id: string, userId: string) =>
  membersPath(id) + '/' + encodeURIComponent(userId) + '/activity'
