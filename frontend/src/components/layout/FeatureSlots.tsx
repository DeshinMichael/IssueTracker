import { type ReactNode, useState } from 'react'
import type { Project } from '../../api/projects'
import {
  features,
  type MemberActionProps,
  type TaskActionProps,
  type TaskSectionProps,
} from '../../app/features'

export function MemberActions(props: MemberActionProps) {
  return features.map(
    ({ MemberAction }, i) =>
      MemberAction && <MemberAction key={i} {...props} />,
  )
}

export function ProjectRemoval({ project }: { project: Project }) {
  const Removal = features.find(
    ({ ProjectRemoval }) => ProjectRemoval,
  )?.ProjectRemoval
  return Removal ? <Removal project={project} /> : null
}

export function TaskActions(props: TaskActionProps) {
  return features.map(
    ({ TaskAction }, i) => TaskAction && <TaskAction key={i} {...props} />,
  )
}

export function TaskSections({
  comments,
  ...props
}: TaskSectionProps & { comments?: ReactNode }) {
  const [history, setHistory] = useState(!comments)
  const History = features.find(({ taskHistory }) => taskHistory)?.taskHistory
  if (!History) return comments
  if (!comments)
    return (
      <section className="task-activity">
        <h2>История</h2>
        <History {...props} />
      </section>
    )
  return (
    <section className="task-activity" aria-label="Обсуждение и история задачи">
      <div
        className="task-activity-switch"
        role="group"
        aria-label="Раздел задачи"
      >
        <button
          type="button"
          aria-pressed={!history}
          onClick={() => setHistory(false)}
        >
          Комментарии
        </button>
        <button
          type="button"
          aria-pressed={history}
          onClick={() => setHistory(true)}
        >
          История
        </button>
      </div>
      {history ? <History {...props} /> : comments}
    </section>
  )
}
