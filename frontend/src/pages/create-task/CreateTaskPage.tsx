import { useLoaderData, useParams } from 'react-router-dom'
import type { Assignee } from '../../api/tasks'
import { BoardContent } from '../../components/board/BoardContent'
import { TaskFormDialog } from './TaskFormDialog'
import type { createTaskLoader } from './createTaskAction'

export function CreateTaskPage() {
  const { id } = useParams()
  const currentUser = useLoaderData<typeof createTaskLoader>()
  if (!id) throw new Response(null, { status: 404 })

  return (
    <BoardContent key={id} projectId={id}>
      {(board) => {
        const assignees = new Map<string, Assignee>()
        if (currentUser) assignees.set(currentUser.id, currentUser)
        for (const task of board.tasks) {
          for (const person of task.assignees) assignees.set(person.id, person)
        }
        return (
          <TaskFormDialog
            projectId={id}
            initialAssignees={[...assignees.values()]}
          />
        )
      }}
    </BoardContent>
  )
}
