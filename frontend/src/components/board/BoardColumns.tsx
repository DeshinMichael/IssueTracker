import { useState } from 'react'
import type { Board } from '../../api/projects'
import type { TaskCardData } from '../../api/tasks'
import { moveRestriction } from './moveRestriction'
import { TaskCard } from './TaskCard'
import type { PendingTaskMove } from './useTaskMove'

const dropLabels = {
  allowed: 'Отпустите, чтобы перенести',
  permission: 'Нет прав на перенос',
  transition: 'Нет перехода из этой колонки',
}

export function BoardColumns({
  board,
  pending,
  onMove,
}: {
  board: Board
  pending: PendingTaskMove | null
  onMove: (task: TaskCardData, targetId: string) => void
}) {
  const [dragStart, setDragStart] = useState<Pick<
    TaskCardData,
    'id' | 'columnId'
  > | null>(null)
  const dragged = board.tasks.find(
    (task) => task.id === dragStart?.id && task.columnId === dragStart.columnId,
  )
  const visibleTasks = board.tasks.map((task) =>
    pending?.task.id === task.id && pending.task.columnId === task.columnId
      ? { ...task, columnId: pending.targetId }
      : task,
  )

  return (
    <div className="board">
      {board.columns.map((column) => {
        const tasks = visibleTasks.filter((task) => task.columnId === column.id)
        const headingId = 'column-' + column.id
        const restriction =
          dragged && moveRestriction(board, dragged, column.id)
        const drop =
          dragged && restriction !== 'current'
            ? (restriction ?? 'allowed')
            : null
        return (
          <section
            className="column"
            key={column.id}
            aria-labelledby={headingId}
            data-drop={drop ?? undefined}
            onDragOver={(event) => {
              if (!drop || pending) return
              event.preventDefault()
              event.dataTransfer.dropEffect =
                drop === 'allowed' ? 'move' : 'none'
            }}
            onDrop={(event) => {
              if (!dragged) return
              event.preventDefault()
              setDragStart(null)
              if (drop === 'allowed' && !pending) onMove(dragged, column.id)
            }}
          >
            <h2 id={headingId}>
              <i aria-hidden="true" />
              {column.name}
              <span className="count">{tasks.length}</span>
            </h2>
            {drop && <p className="drop-label">{dropLabels[drop]}</p>}
            <div className="column-tasks">
              {tasks.map((task) => (
                <TaskCard
                  task={task}
                  board={board}
                  busy={Boolean(pending)}
                  pending={pending?.task.id === task.id}
                  onMove={(targetId) => onMove(task, targetId)}
                  onDrag={(dragging) =>
                    setDragStart(
                      dragging
                        ? { id: task.id, columnId: task.columnId }
                        : null,
                    )
                  }
                  key={task.id}
                />
              ))}
            </div>
          </section>
        )
      })}
    </div>
  )
}
