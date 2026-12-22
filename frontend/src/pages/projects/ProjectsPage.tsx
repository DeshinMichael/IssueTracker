import { useLocation } from 'react-router-dom'
import { useWorkspaceProjects } from '../../app/workspaceProjects'
import { Layout } from '../../components/layout/Layout'
import { ProjectList } from '../../components/projects/ProjectList'
import { Welcome } from '../../components/projects/welcome/Welcome'
import { Status } from '../../components/feedback/Status'

export function ProjectsPage() {
  const { result, retry } = useWorkspaceProjects()
  const location = useLocation()
  const overview = location.pathname === '/'
  const projects = result?.projects
  return (
    <Layout page={overview ? 'Обзор' : 'Мои проекты'}>
      {(typeof location.state?.lostProjectId === 'string' ||
        new URLSearchParams(location.search).get('notice') ===
          'project-unavailable') && (
        <p className="error" role="alert">
          Проект недоступен. Возможно, он удалён или у вас больше нет к нему
          доступа.
        </p>
      )}
      {result?.status === 'error' ? (
        <Status message={result.message} retry={retry} />
      ) : !projects ? (
        <Status message="Загружаем проекты…" />
      ) : projects.length === 0 ? (
        <Welcome />
      ) : (
        <ProjectList projects={projects} />
      )}
    </Layout>
  )
}
