import type { Project } from '../../api/projects'
import { projectSettingsPath } from '../../app/paths'
import { useLoaderData, useRevalidator } from 'react-router-dom'
import { ConfirmRemoval } from '../../components/feedback/ConfirmRemoval'
import { Status } from '../../components/feedback/Status'
import { Layout } from '../../components/layout/Layout'
import type { projectSettingsLoader } from './projectRemovalLoaders'

export function ProjectSettingsPage() {
  const result = useLoaderData<typeof projectSettingsLoader>()
  const { revalidate } = useRevalidator()
  const project = result.status === 'ready' ? result.project : undefined

  return (
    <Layout page="Настройки проекта" project={project}>
      <header className="page-heading removal-heading">
        <h1>Настройки проекта</h1>
      </header>
      {result.status === 'error' ? (
        <Status message={result.message} retry={() => void revalidate()} />
      ) : result.project.currentUserRole?.hasAllPermissions ? (
        <ProjectRemovalSection project={result.project} />
      ) : (
        <p className="muted">Удаление проекта доступно администратору.</p>
      )}
    </Layout>
  )
}
export function ProjectRemovalSection({ project }: { project: Project }) {
  if (!project.currentUserRole?.hasAllPermissions) return null
  return (
    <section className="panel removal-project">
      <h2>Удаление проекта</h2>
      <p className="muted">
        Все задачи, участники, настройки графа и история проекта будут удалены
        безвозвратно.
      </p>
      <ConfirmRemoval
        action={projectSettingsPath(project.id) + '/remove'}
        button="Удалить проект"
        title="Удалить проект безвозвратно?"
        warningTitle="Это действие нельзя отменить"
        warning="Все данные этого проекта будут удалены."
        projectName={project.name}
      />
    </section>
  )
}
