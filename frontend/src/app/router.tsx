import { createBrowserRouter, Navigate } from 'react-router-dom'
import { ProjectsPage } from '../pages/projects/ProjectsPage'
import { CreateProjectPage } from '../pages/create-project/CreateProjectPage'
import { BoardPage } from '../pages/board/BoardPage'
import { createProjectAction } from '../components/projects/form/createProjectAction'
import { Workspace } from './Workspace'
import { projectsLoader, projectsResourcePath } from './workspaceProjects'

export const router = createBrowserRouter([
  { path: projectsResourcePath, loader: projectsLoader },
  {
    element: <Workspace />,
    children: [
      { path: '/', element: <ProjectsPage /> },
      { path: '/projects', element: <ProjectsPage /> },
      {
        path: '/projects/new',
        element: <CreateProjectPage />,
        action: createProjectAction,
      },
      { path: '/projects/:id/board', element: <BoardPage /> },
      { path: '*', element: <Navigate to="/" replace /> },
    ],
  },
])
