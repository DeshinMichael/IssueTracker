export function taskDeadlineClass(date: Date | null, now = new Date()) {
  if (!date) return undefined
  if (date.getTime() < now.getTime()) return 'task-due-overdue'
  if (
    date.getFullYear() === now.getFullYear() &&
    date.getMonth() === now.getMonth() &&
    date.getDate() === now.getDate()
  )
    return 'task-due-today'
  return undefined
}
