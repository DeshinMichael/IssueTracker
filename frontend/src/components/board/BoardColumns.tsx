import type { Board } from '../../api/projects'
import { TaskCard } from './TaskCard'

export function BoardColumns({ board }: { board: Board }) {
  return (
    <div className="board">
      {board.columns.map((column) => {
        const tasks = board.tasks.filter((task) => task.columnId === column.id)
        const headingId = 'column-' + column.id
        return (
          <section
            className="column"
            key={column.id}
            aria-labelledby={headingId}
          >
            <h2 id={headingId}>
              <i aria-hidden="true" />
              {column.name}
              <span className="count">{tasks.length}</span>
            </h2>
            <div className="column-tasks">
              {tasks.map((task) => (
                <TaskCard
                  task={task}
                  projectId={board.project.id}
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
