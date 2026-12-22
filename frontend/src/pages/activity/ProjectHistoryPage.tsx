import { useCallback, useState } from 'react'
import { Link } from 'react-router-dom'
import {
  listHistory,
  projectHistoryEndpoint,
  type ActivityEvent,
} from '../../api/history'
import { getBoard } from '../../api/projects'
import {
  boardPath,
  memberActivityPath,
  membersPath,
  taskPath,
} from '../../app/paths'
import { useResource } from '../../hooks/useResource'
import {
  ActivityLayout,
  useActivityMembers,
  useActivityProjectId,
} from './ActivityLayout'
import { PagedActivity } from './PagedActivity'
import { describeEvent, eventLabels, eventTime } from './describeEvent'

const periods = [
  { days: '1', label: 'Сегодня' },
  { days: '7', label: 'Последние 7 дней' },
  { days: '30', label: 'Последние 30 дней' },
  { days: '', label: 'Всё время' },
]
const defaultPeriod = '7'

function fromPeriod(period: string) {
  if (!period) return undefined
  const today = new Date()
  return new Date(
    today.getFullYear(),
    today.getMonth(),
    today.getDate() - Number(period) + 1,
  ).toISOString()
}

export function ProjectHistoryPage() {
  const projectId = useActivityProjectId()
  return (
    <ActivityLayout
      projectId={projectId}
      title="Журнал событий"
      subtitle="Аудит изменений проекта, графа, участников, ролей и задач."
    >
      <ProjectHistory key={projectId} projectId={projectId} />
    </ActivityLayout>
  )
}

function ProjectHistory({ projectId }: { projectId: string }) {
  const [period, setPeriod] = useState(defaultPeriod)
  const [eventType, setEventType] = useState('')
  const [actorId, setActorId] = useState('')
  const { result: roster, retry: retryRoster } = useActivityMembers(projectId)
  const members = roster.status === 'ready' ? roster.data : []
  const memberIds = new Set(members.map(({ user }) => user.id))
  const loadBoard = useCallback(
    (signal: AbortSignal) => getBoard(projectId, signal),
    [projectId],
  )
  const { result: board } = useResource(loadBoard)
  const taskIds = new Set(
    board.status === 'ready' ? board.data.tasks.map(({ id }) => id) : [],
  )

  const loadPage = useCallback(
    (offset: number, signal: AbortSignal) =>
      listHistory(projectHistoryEndpoint(projectId), offset, signal, {
        from: fromPeriod(period),
        eventType,
        actorId,
      }),
    [projectId, period, eventType, actorId],
  )

  return (
    <>
      <div
        className="panel history-filters"
        role="group"
        aria-label="Фильтры журнала"
      >
        <label>
          Период
          <select
            value={period}
            onChange={(event) => setPeriod(event.target.value)}
          >
            {periods.map(({ days, label }) => (
              <option key={days} value={days}>
                {label}
              </option>
            ))}
          </select>
        </label>
        <label>
          Тип события
          <select
            value={eventType}
            onChange={(event) => setEventType(event.target.value)}
          >
            <option value="">Все события</option>
            {Object.entries(eventLabels).map(([type, label]) => (
              <option key={type} value={type}>
                {label}
              </option>
            ))}
          </select>
        </label>
        <label>
          Участник
          <select
            value={actorId}
            onChange={(event) => setActorId(event.target.value)}
            disabled={roster.status !== 'ready'}
          >
            <option value="">
              {roster.status === 'loading' ? 'Загрузка…' : 'Все участники'}
            </option>
            {members.map(({ user }) => (
              <option key={user.id} value={user.id}>
                {user.name}
              </option>
            ))}
          </select>
        </label>
        <button
          type="button"
          className="secondary"
          onClick={() => {
            setPeriod(defaultPeriod)
            setEventType('')
            setActorId('')
          }}
        >
          Сбросить
        </button>
        {roster.status === 'error' && (
          <p className="history-filter-error muted">
            Фильтр по участникам недоступен.{' '}
            <button
              type="button"
              className="activity-link"
              onClick={retryRoster}
            >
              Повторить
            </button>
          </p>
        )}
      </div>
      <PagedActivity
        key={JSON.stringify([period, eventType, actorId])}
        loadPage={loadPage}
        loading="Загружаем журнал…"
        empty="За выбранный период с этими фильтрами событий нет."
      >
        {({ items, total }) => (
          <>
            <div
              className="history-table-container"
              tabIndex={0}
              role="region"
              aria-label="События проекта"
            >
              <table className="history-table">
                <thead>
                  <tr>
                    <th scope="col">Событие</th>
                    <th scope="col">Участник</th>
                    <th scope="col">Дата и время</th>
                    <th scope="col">Объект</th>
                  </tr>
                </thead>
                <tbody>
                  {items.map((event) => (
                    <ProjectEvent
                      key={event.id}
                      event={event}
                      projectId={projectId}
                      taskIds={taskIds}
                      memberIds={memberIds}
                    />
                  ))}
                </tbody>
              </table>
            </div>
            <p className="muted history-count" role="status">
              Показано {items.length} из {total}
            </p>
          </>
        )}
      </PagedActivity>
    </>
  )
}

function ProjectEvent({
  event,
  projectId,
  taskIds,
  memberIds,
}: {
  event: ActivityEvent
  projectId: string
  taskIds: Set<string>
  memberIds: Set<string>
}) {
  const { label, details } = describeEvent(event)
  const objectName = event.eventType.startsWith('COMMENT_')
    ? 'Комментарий'
    : event.objectName
  let objectPath: string | undefined
  if (
    event.taskId &&
    event.eventType !== 'TASK_DELETED' &&
    taskIds.has(event.taskId)
  )
    objectPath = taskPath(projectId, event.taskId)
  if (event.eventType.startsWith('MEMBER_') && memberIds.has(event.objectId))
    objectPath = membersPath(projectId)
  if (
    event.eventType === 'PROJECT_CREATED' ||
    event.eventType === 'PROJECT_UPDATED'
  )
    objectPath = boardPath(projectId)

  return (
    <tr>
      <td>
        <strong>{label}</strong>
        {details.length > 0 && (
          <p className="muted activity-details">{details.join(' · ')}</p>
        )}
      </td>
      <td>
        {memberIds.has(event.actor.id) ? (
          <Link
            className="activity-link"
            to={memberActivityPath(projectId, event.actor.id)}
          >
            {event.actor.name}
          </Link>
        ) : (
          event.actor.name
        )}
      </td>
      <td className="muted">
        <time dateTime={event.createdAt}>
          {eventTime(event.createdAt, new Date()).full}
        </time>
      </td>
      <td>
        {objectPath ? (
          <Link className="activity-link" to={objectPath}>
            {objectName}
          </Link>
        ) : (
          objectName
        )}
      </td>
    </tr>
  )
}
