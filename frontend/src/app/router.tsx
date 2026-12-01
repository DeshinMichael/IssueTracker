import { createBrowserRouter, Navigate } from 'react-router-dom'
import { ProjectsPage } from '../pages/projects/ProjectsPage'
import { CreateProjectPage } from '../pages/create-project/CreateProjectPage'
import { BoardPage } from '../pages/board/BoardPage'
import { CreateTaskPage } from '../pages/create-task/CreateTaskPage'
import { TaskDetailsPage } from '../pages/task-details/TaskDetailsPage'
import { taskDetailsLoader } from '../pages/task-details/taskDetailsLoader'
import {
  createTaskAction,
  createTaskLoader,
} from '../pages/create-task/createTaskAction'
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
