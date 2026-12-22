import { GitFork } from 'lucide-react'
import { workflowPath } from '../paths'
import type { Feature } from '../features'
export default {
  routes: [
    {
      path: '/projects/:id/workflow',
      lazy: async () => ({
        Component: (await import('../../pages/workflow/WorkflowPage'))
          .WorkflowPage,
      }),
    },
  ],
  projectLinks: [
    { label: 'Граф переходов', icon: GitFork, path: workflowPath, order: 10 },
  ],
} satisfies Feature
