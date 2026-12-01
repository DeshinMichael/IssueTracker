export const boardPath = (id: string) =>
  '/projects/' + encodeURIComponent(id) + '/board'

export const newTaskPath = (id: string) =>
  '/projects/' + encodeURIComponent(id) + '/tasks/new'

export const taskPath = (projectId: string, taskId: string) =>
  '/projects/' +
  encodeURIComponent(projectId) +
  '/tasks/' +
  encodeURIComponent(taskId)
