import {
  Navigate,
  useLoaderData,
  useLocation,
  useRevalidator,
  type LoaderFunctionArgs,
} from 'react-router-dom'
import { getBoard } from '../../api/projects'
import { ApiError, isRecord, requestJson } from '../../api/request'
import { loginPathFor, projectUnavailablePath } from '../../app/paths'
import { MemberActions } from '../../components/layout/FeatureSlots'
import { Layout } from '../../components/layout/Layout'
import { Status } from '../../components/feedback/Status'

interface Member {
  user: { id: string; name: string; email: string }
  role: { name: string; hasAllPermissions: boolean }
}

function isMember(value: unknown): value is Member {
  if (!isRecord(value) || !isRecord(value.user) || !isRecord(value.role))
    return false
  return (
    typeof value.user.id === 'string' &&
    typeof value.user.name === 'string' &&
    typeof value.user.email === 'string' &&
    typeof value.role.name === 'string' &&
    typeof value.role.hasAllPermissions === 'boolean'
  )
}

export async function membersLoader({ params, request }: LoaderFunctionArgs) {
  if (!params.id) throw new Response(null, { status: 404 })
  const { signal } = request
  try {
    const [board, data] = await Promise.all([
      getBoard(params.id, signal),
      requestJson(
        '/api/projects/' + encodeURIComponent(params.id) + '/members',
        { signal },
      ),
    ])
    if (
      !isRecord(data) ||
      !Array.isArray(data.items) ||
      !data.items.every(isMember)
    )
      throw new ApiError('Не удалось прочитать список участников.')
    return {
      status: 'ready' as const,
      project: board.project,
      members: data.items,
    }
  } catch (error) {
    if (signal.aborted) throw error
    return {
      status: 'error' as const,
      code: error instanceof ApiError ? error.code : undefined,
      httpStatus: error instanceof ApiError ? error.status : undefined,
      message:
        error instanceof Error
          ? error.message
          : 'Не удалось загрузить участников.',
    }
  }
}

export function ProjectMembers() {
  const result = useLoaderData<typeof membersLoader>()
  const location = useLocation()
  const { revalidate } = useRevalidator()
  if (result.status === 'error') {
    if (result.httpStatus === 401)
      return <Navigate to={loginPathFor(location, true)} replace />
    if (result.code === 'PROJECT_NOT_FOUND')
      return <Navigate to={projectUnavailablePath} replace />
    return (
      <Layout page="Участники">
        <Status message={result.message} retry={() => void revalidate()} />
      </Layout>
    )
  }
  const { project, members } = result
  const administratorCount = members.filter(
    ({ role }) => role.hasAllPermissions,
  ).length
  return (
    <Layout page="Участники" project={project}>
      <header className="page-heading">
        <h1>Участники</h1>
      </header>
      <ul className="panel project-member-list">
        {members.map((member) => (
          <li key={member.user.id}>
            <div>
              <strong>{member.user.name}</strong>
              <p className="muted">
                {member.user.email} · {member.role.name}
              </p>
            </div>
            <div>
              <MemberActions
                project={project}
                member={member}
                administratorCount={administratorCount}
              />
            </div>
          </li>
        ))}
      </ul>
      {members.length === 0 && <p className="muted">Участников нет.</p>}
    </Layout>
  )
}
