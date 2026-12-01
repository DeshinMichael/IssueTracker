export const loginPath = '/login'
export const registerPath = '/register'
export const projectsPath = '/projects'

export function loginPathFor(url: URL) {
  const params = new URLSearchParams({ next: url.pathname + url.search })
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
    pathname === projectsPath ||
    pathname.startsWith(projectsPath + '/')
  )
    return pathname + search + hash
  return projectsPath
}

export const boardPath = (id: string) =>
  '/projects/' + encodeURIComponent(id) + '/board'
