export const boardPath = (id: string) =>
  '/projects/' + encodeURIComponent(id) + '/board'

export const newTaskPath = (id: string) =>
  '/projects/' + encodeURIComponent(id) + '/tasks/new'
