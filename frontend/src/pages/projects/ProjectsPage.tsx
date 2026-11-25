import { useLocation } from 'react-router-dom'
import { useWorkspaceProjects } from '../../app/workspaceProjects'
import { Layout } from '../../components/layout/Layout'
import { ProjectList } from '../../components/projects/ProjectList'
import { Welcome } from '../../components/projects/welcome/Welcome'
import { Status } from '../../components/feedback/Status'

export function ProjectsPage() {
  const { result, retry } = useWorkspaceProjects()
  const overview = useLocation().pathname === '/'
  const projects = result?.projects
  return (
    <Layout page={overview ? 'Обзор' : 'Мои проекты'}>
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
