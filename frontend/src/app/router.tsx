import { createBrowserRouter, Navigate } from 'react-router-dom'
import { ProjectsPage } from '../pages/projects/ProjectsPage'
import { CreateProjectPage } from '../pages/create-project/CreateProjectPage'
import { BoardPage } from '../pages/board/BoardPage'
import { CreateTaskPage } from '../pages/create-task/CreateTaskPage'
import {
  createTaskAction,
  createTaskLoader,
} from '../pages/create-task/createTaskAction'
import { TaskDetailsPage } from '../pages/task-details/TaskDetailsPage'
import { taskDetailsLoader } from '../pages/task-details/taskDetailsLoader'
import { LoginPage } from '../pages/login/LoginPage'
import { loginAction } from '../pages/login/loginAction'
import { RegisterPage } from '../pages/register/RegisterPage'
import { registerAction } from '../pages/register/registerAction'
import { createProjectAction } from '../pages/create-project/createProjectAction'
import { SessionError } from '../components/feedback/SessionError'
import { Status } from '../components/feedback/Status'
import { loginPath, logoutPath, registerPath } from './paths'
import { logoutAction } from './logoutAction'
import { requireSession, workspaceRouteId } from './session'
import { Workspace } from './Workspace'
import { projectsLoader, projectsResourcePath } from './workspaceProjects'

export const router = createBrowserRouter([
  { path: loginPath, element: <LoginPage />, action: loginAction },
  { path: registerPath, element: <RegisterPage />, action: registerAction },
  { path: logoutPath, action: logoutAction },
  { path: projectsResourcePath, loader: projectsLoader },
  {
    id: workspaceRouteId,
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
      {
        path: '/projects/:id/tasks/new',
        element: <CreateTaskPage />,
        loader: createTaskLoader,
        action: createTaskAction,
      },
      {
        path: '/projects/:id/tasks/:taskId',
        element: <TaskDetailsPage />,
        loader: taskDetailsLoader,
      },
      { path: '*', element: <Navigate to="/" replace /> },
    ],
  },
])
