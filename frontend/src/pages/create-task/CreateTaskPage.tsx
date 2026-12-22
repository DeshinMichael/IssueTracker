import { useLoaderData, useParams, useRevalidator } from 'react-router-dom'
import { BoardContent } from '../../components/board/BoardContent'
import { TaskFormDialog } from './TaskFormDialog'
import type { createTaskLoader } from './createTaskAction'

export function CreateTaskPage() {
  const { id } = useParams()
  const { assignees, assigneeError } = useLoaderData<typeof createTaskLoader>()
  const { revalidate } = useRevalidator()
  if (!id) throw new Response(null, { status: 404 })

  return (
    <BoardContent key={id} projectId={id}>
      {() => (
        <TaskFormDialog
          projectId={id}
          assignees={assignees}
          assigneeError={assigneeError}
          retryAssignees={() => void revalidate()}
        />
      )}
    </BoardContent>
  )
}
