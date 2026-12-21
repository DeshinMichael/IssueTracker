import { useCallback } from 'react'
import { listHistory, taskHistoryEndpoint } from '../../api/history'
import type { TaskSectionProps } from '../../app/features'
import { describeEvent, eventTime, initials } from './describeEvent'
import { PagedActivity } from './PagedActivity'

export function TaskActivity({ projectId, taskId }: TaskSectionProps) {
  const loadHistory = useCallback(
    (offset: number, signal: AbortSignal) =>
      listHistory(taskHistoryEndpoint(projectId, taskId), offset, signal),
    [projectId, taskId],
  )
  const now = new Date()
  return (
    <PagedActivity
      key="history"
      loadPage={loadHistory}
      loading="Загружаем историю задачи…"
      empty="В истории задачи пока нет событий."
    >
      {({ items }) => (
        <ol className="task-activity-list">
          {items.map((event) => {
            const { label, details } = describeEvent(event)
            return (
              <li key={event.id}>
                <ActivityAuthor
                  name={event.actor.name}
                  stamp={event.createdAt}
                  now={now}
                />
                <div className="task-activity-entry">
                  <p>{label}</p>
                  {details.length > 0 && (
                    <p className="muted activity-details">
                      {details.join(' · ')}
                    </p>
                  )}
                </div>
              </li>
            )
          })}
        </ol>
      )}
    </PagedActivity>
  )
}

function ActivityAuthor({
  name,
  stamp,
  now,
}: {
  name: string
  stamp: string
  now: Date
}) {
  return (
    <div className="task-activity-author">
      <span className="activity-avatar" aria-hidden="true">
        {initials(name)}
      </span>
      <div>
        <strong>{name}</strong>
        <time className="muted" dateTime={stamp}>
          {eventTime(stamp, now).full}
        </time>
      </div>
    </div>
  )
}
