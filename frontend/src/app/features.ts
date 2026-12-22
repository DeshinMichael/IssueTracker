/// <reference types="vite/client" />
import type { ComponentType, ReactNode } from 'react'
import type { LucideIcon } from 'lucide-react'
import type {
  ActionFunction,
  LoaderFunction,
  RouteObject,
} from 'react-router-dom'
import type { Board, Project } from '../api/projects'
import type { TaskDetails } from '../api/tasks'

type Page = {
  Page: ComponentType
  loader: LoaderFunction
  action?: ActionFunction
}
type ProjectLink = {
  label: string
  icon: LucideIcon
  path: (id: string) => string
  order: number
}
export type MemberActionProps = {
  project: Project
  member: {
    user: { id: string; name: string }
    role: { hasAllPermissions: boolean }
  }
  administratorCount: number
}
export type TaskSectionProps = { projectId: string; taskId: string }
export type TaskActionProps = { project: Project; task: TaskDetails }
export interface Feature {
  projectSettings?: Page
  projectSettingsFallback?: Page
  ProjectRemoval?: ComponentType<{ project: Project }>
  publicRoutes?: RouteObject[]
  routes?: RouteObject[]
  projectLinks?: ProjectLink[]
  invitationLink?: boolean
  members?: Page
  MembersProvider?: ComponentType<{ children: ReactNode }>
  MemberAction?: ComponentType<MemberActionProps>
  taskDetails?: Page
  TaskAction?: ComponentType<TaskActionProps>
  taskHistory?: ComponentType<TaskSectionProps>
  deadlineClass?: (date: Date | null) => string | undefined
  BoardFilters?: ComponentType<{
    projectId: string
    params: URLSearchParams
    onChange: (params: URLSearchParams) => void
    disabled: boolean
  }>
  enrichBoard?: (
    board: Board,
    userId: string,
    signal: AbortSignal,
  ) => Promise<Board>
  scheduleBoardRefresh?: (controls: {
    check: () => void
    pause: () => void
  }) => {
    ready: () => boolean
    afterRequest: () => void
    cancel: () => void
    dispose: () => void
  }
}

const registered = import.meta.glob<Feature>('./issues/*.tsx', {
  eager: true,
  import: 'default',
})
export const features = Object.values(registered)
export function projectSettingsFeature() {
  return (
    features.find(({ projectSettings }) => projectSettings)?.projectSettings ??
    features.find(({ projectSettingsFallback }) => projectSettingsFallback)
      ?.projectSettingsFallback
  )
}
