import {
  ProjectRemovalSection,
  ProjectSettingsPage,
} from '../../pages/project-removal/ProjectSettingsPage'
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
import type { Feature } from '../features'
export default {
  routes: [
    { path: '/projects/:id/settings/remove', action: removeProjectAction },
    { path: '/projects/:id/members/remove', action: removeMemberAction },
    { path: '/projects/:id/tasks/:taskId/remove', action: removeTaskAction },
  ],
  projectSettingsFallback: {
    Page: ProjectSettingsPage,
    loader: projectSettingsLoader,
  },
  ProjectRemoval: ProjectRemovalSection,
  MembersProvider: RemovalProvider,
  MemberAction: RemoveMember,
  TaskAction: RemoveTask,
} satisfies Feature
