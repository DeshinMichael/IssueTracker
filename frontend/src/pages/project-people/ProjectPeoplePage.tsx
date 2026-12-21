import { useState } from 'react'
import {
  useActionData,
  useLoaderData,
  useNavigation,
  useRevalidator,
} from 'react-router-dom'
import { Status } from '../../components/feedback/Status'
import { Layout } from '../../components/layout/Layout'
import { MemberActions } from '../../components/layout/FeatureSlots'
import { PeopleDialog, type PeopleDialogMode } from './PeopleDialog'
import type {
  projectPeopleAction,
  projectPeopleLoader,
} from './projectPeopleRoute'
import { SentInvitations } from './SentInvitations'

export function ProjectPeoplePage() {
  const data = useLoaderData<typeof projectPeopleLoader>()
  const action = useActionData<typeof projectPeopleAction>()
  const { revalidate } = useRevalidator()
  const pending = useNavigation().state !== 'idle'
  const [tab, setTab] = useState<'members' | 'invitations' | 'roles'>('members')
  const [dialog, setDialog] = useState<PeopleDialogMode | null>(null)
  const [notice, setNotice] = useState('')

  if (data.status === 'error') {
    return (
      <Layout page="Участники">
        <Status message={data.message} retry={() => void revalidate()} />
      </Layout>
    )
  }

  const roles = data.roles.filter(
    (role) => data.admin || !role.hasAllPermissions,
  )
  const administratorCount = data.members.filter(
    ({ role }) => role.hasAllPermissions,
  ).length
  const sentCount =
    data.sent?.status === 'ready' ? data.sent.items.length : null
  const showingInvitations = tab === 'invitations' && data.sent !== null

  return (
    <Layout page="Участники" project={data.project}>
      <div className="people-heading">
        <div>
          <h1>Участники</h1>
          <p className="subtitle">
            Управляйте доступом и отслеживайте приглашения.
          </p>
        </div>
        <div className="people-heading-actions">
          <button
            type="button"
            className="secondary"
            aria-pressed={tab === 'roles'}
            onClick={() => setTab(tab === 'roles' ? 'members' : 'roles')}
          >
            Роли проекта
          </button>
          {data.canInvite && (
            <button
              type="button"
              className="primary"
              onClick={() => setDialog({ kind: 'invite' })}
            >
              Пригласить
            </button>
          )}
        </div>
      </div>
      <nav className="people-tabs" aria-label="Состав проекта">
        <button
          type="button"
          aria-pressed={tab !== 'roles' && !showingInvitations}
          onClick={() => setTab('members')}
        >
          Участники · {data.members.length}
        </button>
        {data.sent && (
          <button
            type="button"
            aria-pressed={showingInvitations}
            onClick={() => setTab('invitations')}
          >
            Приглашения{sentCount !== null ? ' · ' + sentCount : ''}
          </button>
        )}
      </nav>
      {action?.error && !pending && (
        <p className="error people-feedback" role="alert">
          {action.error}
        </p>
      )}
      {!pending && (action?.success || notice) && (
        <p className="people-feedback" role="status">
          {notice || action?.success}
        </p>
      )}

      {tab === 'roles' ? (
        <section
          className="panel people-panel"
          aria-labelledby="people-roles-title"
        >
          <header className="people-section-heading">
            <h2 id="people-roles-title">Роли проекта</h2>
            {data.canCreateRole && (
              <button
                type="button"
                className="primary"
                onClick={() => setDialog({ kind: 'create-role' })}
              >
                Создать роль
              </button>
            )}
          </header>
          <ul className="people-list">
            {data.roles.map((role) => (
              <li key={role.id}>
                <div>
                  <strong>{role.name}</strong>
                  {role.description && (
                    <p className="muted">{role.description}</p>
                  )}
                </div>
              </li>
            ))}
          </ul>
        </section>
      ) : showingInvitations && data.sent ? (
        <SentInvitations
          result={data.sent}
          pending={pending}
          retry={() => void revalidate()}
        />
      ) : (
        <>
          <div className="people-table-wrap">
            <table className="people-table" aria-label="Участники проекта">
              <thead>
                <tr>
                  <th scope="col">Участник</th>
                  <th scope="col">Роль</th>
                  <th scope="col">Статус</th>
                  <th scope="col">Действие</th>
                </tr>
              </thead>
              <tbody>
                {data.members.map((member) => (
                  <tr key={member.user.id}>
                    <th scope="row">
                      <strong>{member.user.name}</strong>
                      <span className="muted people-email">
                        {member.user.email}
                      </span>
                    </th>
                    <td>{member.role.name}</td>
                    <td className="muted">Активен</td>
                    <td>
                      <div className="member-actions">
                        {data.canAssignRole &&
                          (data.admin || !member.role.hasAllPermissions) && (
                            <button
                              className="people-text-action"
                              type="button"
                              aria-label={'Изменить роль: ' + member.user.name}
                              onClick={() =>
                                setDialog({ kind: 'assign-role', member })
                              }
                            >
                              Изменить роль
                            </button>
                          )}
                        <MemberActions
                          project={data.project}
                          member={member}
                          administratorCount={administratorCount}
                        />
                      </div>
                    </td>
                  </tr>
                ))}
                {!data.members.length && (
                  <tr>
                    <td colSpan={4}>Участников нет.</td>
                  </tr>
                )}
              </tbody>
            </table>
          </div>
          {data.sent && (
            <SentInvitations
              result={data.sent}
              pending={pending}
              compact
              retry={() => void revalidate()}
            />
          )}
        </>
      )}

      {dialog && (
        <PeopleDialog
          mode={dialog}
          roles={roles}
          onClose={() => setDialog(null)}
          onSuccess={(message) => {
            setNotice(message)
            setDialog(null)
          }}
        />
      )}
    </Layout>
  )
}
