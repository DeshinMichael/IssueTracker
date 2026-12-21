import { GitFork } from 'lucide-react'
import { WorkflowPage } from '../../pages/workflow/WorkflowPage'
import '../../styles/workflow.css'
import { workflowPath } from '../paths'
import type { Feature } from '../features'
export default {
  routes: [{ path: '/projects/:id/workflow', element: <WorkflowPage /> }],
  projectLinks: [
    { label: 'Граф переходов', icon: GitFork, path: workflowPath, order: 10 },
  ],
} satisfies Feature
