import { useLocation } from 'react-router-dom'
import { getProjects } from '../../api/projects'
import { Layout } from '../../components/layout/Layout'
import { ProjectList } from '../../components/projects/ProjectList'
import { Welcome } from '../../components/projects/welcome/Welcome'
import { Status } from '../../components/feedback/Status'
import { useResource } from '../../hooks/useResource'

export function ProjectsPage() {
  const { result, retry } = useResource(getProjects)
  const overview = useLocation().pathname === '/'
  const projects = result.status === 'ready' ? result.data : undefined
  return (
    <Layout page={overview ? 'Обзор' : 'Мои проекты'} projects={projects}>
      {result.status === 'error' ? (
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
