import { createBrowserRouter, Navigate } from 'react-router-dom'
import { ProjectsPage } from '../pages/projects/ProjectsPage'
import { CreateProjectPage } from '../pages/create-project/CreateProjectPage'
import { BoardPage } from '../pages/board/BoardPage'
import { LoginPage } from '../pages/login/LoginPage'
import { loginAction } from '../pages/login/loginAction'
import { createProjectAction } from '../components/projects/form/createProjectAction'
import { SessionError } from '../components/feedback/SessionError'
import { Status } from '../components/feedback/Status'
import { loginPath } from './paths'
import { requireSession } from './session'
import { Workspace } from './Workspace'
import { projectsLoader, projectsResourcePath } from './workspaceProjects'

export const router = createBrowserRouter([
  { path: loginPath, element: <LoginPage />, action: loginAction },
  { path: projectsResourcePath, loader: projectsLoader },
  {
    loader: requireSession,
    element: <Workspace />,
    ErrorBoundary: SessionError,
    hydrateFallbackElement: (
      <main className="session-feedback">
        <Status message="Проверяем сеанс…" />
      </main>
    ),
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
