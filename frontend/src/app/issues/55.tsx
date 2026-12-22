import { Link } from 'react-router-dom'
import { History } from 'lucide-react'
import { MemberActivityPage } from '../../pages/activity/MemberActivityPage'
import { ProjectHistoryPage } from '../../pages/activity/ProjectHistoryPage'
import { TaskActivity } from '../../pages/activity/TaskActivity'
import '../../styles/history.css'
import { memberActivityPath, projectHistoryPath } from '../paths'
import type { Feature, MemberActionProps } from '../features'
function MemberActivityLink({ project, member }: MemberActionProps) {
  return (
    <Link
      className="activity-link"
      to={memberActivityPath(project.id, member.user.id)}
      aria-label={'Активность участника ' + member.user.name}
    >
      Активность
    </Link>
  )
}
export default {
  routes: [
    { path: '/projects/:id/history', element: <ProjectHistoryPage /> },
    {
      path: '/projects/:id/members/:userId/activity',
      element: <MemberActivityPage />,
    },
  ],
  projectLinks: [
    {
      label: 'Журнал событий',
      icon: History,
      path: projectHistoryPath,
      order: 30,
    },
  ],
  MemberAction: MemberActivityLink,
  taskHistory: TaskActivity,
} satisfies Feature
