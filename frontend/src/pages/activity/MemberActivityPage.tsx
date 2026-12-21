import { useCallback } from 'react'
import { Link, useParams } from 'react-router-dom'
import {
  listHistory,
  memberActivityEndpoint,
  type ActivityEvent,
} from '../../api/history'
import { memberActivityPath, membersPath } from '../../app/paths'
import { Status } from '../../components/feedback/Status'
import {
  ActivityLayout,
  useActivityMembers,
  useActivityProjectId,
} from './ActivityLayout'
import { ActivityError, PagedActivity } from './PagedActivity'
import { describeEvent, eventTime, initials } from './describeEvent'

export function MemberActivityPage() {
  const projectId = useActivityProjectId()
  const { userId } = useParams()
  if (!userId) throw new Response(null, { status: 404 })
  return (
    <ActivityLayout
      projectId={projectId}
      title="Активность участника"
      subtitle="Хронология действий в рамках текущего проекта."
      action={
        <Link className="secondary" to={membersPath(projectId)}>
          К участникам
        </Link>
      }
    >
      <div className="member-activity">
        <MemberProfile key={projectId} projectId={projectId} userId={userId} />
        <section
          className="panel member-timeline"
          aria-labelledby="latest-activity"
        >
          <h2 id="latest-activity">Последние действия</h2>
          <MemberTimeline
            key={memberActivityPath(projectId, userId)}
            projectId={projectId}
            userId={userId}
          />
        </section>
      </div>
    </ActivityLayout>
  )
}

function MemberProfile({
  projectId,
  userId,
}: {
  projectId: string
  userId: string
}) {
  const { result, retry } = useActivityMembers(projectId)
  if (result.status === 'loading')
    return <Status message="Загружаем профиль…" />
  if (result.status === 'error')
    return <ActivityError error={result.error} retry={retry} />
  const member = result.data.find(({ user }) => user.id === userId)
  if (!member)
    return (
      <p className="panel member-profile muted">
        Участник не найден в проекте.
      </p>
    )
  return (
    <section className="panel member-profile" aria-label="Данные участника">
      <span className="activity-avatar" aria-hidden="true">
        {initials(member.user.name)}
      </span>
      <h2>{member.user.name}</h2>
      <p className="muted">{member.user.email}</p>
      <span className="member-role">{member.role.name}</span>
      <p className="muted">Активный участник проекта</p>
    </section>
  )
}

function MemberTimeline({
  projectId,
  userId,
}: {
  projectId: string
  userId: string
}) {
  const loadPage = useCallback(
    (offset: number, signal: AbortSignal) =>
      listHistory(memberActivityEndpoint(projectId, userId), offset, signal),
    [projectId, userId],
  )
  return (
    <PagedActivity
      loadPage={loadPage}
      loading="Загружаем активность…"
      empty="У участника пока нет событий в проекте."
    >
      {({ items }) => <TimelineEvents items={items} />}
    </PagedActivity>
  )
}

function TimelineEvents({ items }: { items: ActivityEvent[] }) {
  const now = new Date()
  const days = new Map<string, ActivityEvent[]>()
  for (const event of items) {
    const { heading } = eventTime(event.createdAt, now)
    const group = days.get(heading)
    if (group) group.push(event)
    else days.set(heading, [event])
  }
  return (
    <div className="timeline-days">
      {Array.from(days, ([day, events]) => (
        <section key={day}>
          <h3>{day}</h3>
          <ol className="timeline-events">
            {events.map((event) => {
              const { label, details } = describeEvent(event)
              return (
                <li
                  key={event.id}
                  className="timeline-event"
                  data-comment={event.eventType.startsWith('COMMENT_')}
                >
                  <span className="timeline-dot" aria-hidden="true" />
                  <div>
                    <p>
                      <strong>{label}</strong> · {event.objectName}
                    </p>
                    {details.length > 0 && (
                      <p className="muted activity-details">
                        {details.join(' · ')}
                      </p>
                    )}
                    <p className="muted timeline-meta">
                      <time dateTime={event.createdAt}>
                        {eventTime(event.createdAt, now).time}
                      </time>{' '}
                      · {event.actor.name}
                    </p>
                  </div>
                </li>
              )
            })}
          </ol>
        </section>
      ))}
    </div>
  )
}
