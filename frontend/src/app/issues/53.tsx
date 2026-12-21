import { Settings } from 'lucide-react'
import { ProjectSettingsPage } from '../../pages/project-removal/ProjectSettingsPage'
import { projectSettingsLoader } from '../../pages/project-removal/projectRemovalLoaders'
import {
  RemoveMember,
  RemoveTask,
  RemovalProvider,
} from '../../pages/project-removal/RemovalSlots'
import {
  removeMemberAction,
  removeProjectAction,
  removeTaskAction,
} from '../../pages/project-removal/removalActions'
import '../../styles/removal.css'
import { projectSettingsPath } from '../paths'
import type { Feature } from '../features'
export default {
  routes: [
    {
      path: '/projects/:id/settings',
      element: <ProjectSettingsPage />,
      loader: projectSettingsLoader,
      action: removeProjectAction,
    },
    { path: '/projects/:id/members/remove', action: removeMemberAction },
    { path: '/projects/:id/tasks/:taskId/remove', action: removeTaskAction },
  ],
  projectLinks: [
    {
      label: 'Настройки проекта',
      icon: Settings,
      path: projectSettingsPath,
      order: 50,
    },
  ],
  MembersProvider: RemovalProvider,
  MemberAction: RemoveMember,
  TaskAction: RemoveTask,
} satisfies Feature
