import { Plus } from 'lucide-react'
import { useEffect, useRef, useState } from 'react'
import { Navigate, useLocation } from 'react-router-dom'
import { getBoard, type Board } from '../../api/projects'
import { ApiError } from '../../api/request'
import {
  getWorkflow,
  saveWorkflow,
  type Workflow,
  type WorkflowEdge,
  type WorkflowRole,
} from '../../api/workflow'
import { loginPathFor } from '../../app/paths'
import { WorkflowColumnsEditor } from './WorkflowColumnsEditor'
import { taskCountLabel, WorkflowGraph } from './WorkflowGraph'
import { WorkflowTransitionsEditor } from './WorkflowTransitionsEditor'
import {
  colorsForSavedColumns,
  loadWorkflowColors,
  saveWorkflowColors,
} from './workflowColors'
import {
  analyzeWorkflowDraft,
  canChangeWorkflow,
  isLocal,
  workflowDraft,
  workflowOperations,
  type WorkflowDraft,
} from './workflowDraft'

type Panel =
  | { kind: 'summary' | 'add' | 'start' | 'create' }
  | { kind: 'column' | 'edge'; id: string }
  | { kind: 'return'; id?: string }

export function WorkflowEditor({
  initial,
  board,
  userId,
  roles,
  role,
}: {
  initial: Workflow
  board: Board
  userId: string
  roles: WorkflowRole[]
  role: WorkflowRole
}) {
  const projectId = board.project.id
  const colorKey = `issuetracker:workflow-colors:${userId}:${projectId}`
  const [saved, setSaved] = useState(initial)
  const [savedColors, setSavedColors] = useState(() =>
    loadWorkflowColors(colorKey),
  )
  const [draft, setDraft] = useState(() => workflowDraft(initial, savedColors))
  const [tasks, setTasks] = useState(board.tasks)
  const [panel, setPanel] = useState<Panel>({ kind: 'summary' })
  const [focusedEdge, selectEdge] = useState<WorkflowEdge>()
  const [preview, setPreview] = useState<WorkflowEdge[]>([])
  const [showSaved, setShowSaved] = useState(false)
  const [conflict, setConflict] = useState<Workflow | null>(null)
  const [pending, setPending] = useState(false)
  const [expired, setExpired] = useState(false)
  const [feedback, setFeedback] = useState<{
    message: string
    error: boolean
    colorWarning?: boolean
  } | null>(null)
  const request = useRef<AbortController | null>(null)
  const boardSection = useRef<HTMLElement>(null)
  const inspector = useRef<HTMLElement>(null)
  const inspectorWasOpen = useRef(false)
  const location = useLocation()
  const projectScope = ['PROJECT', projectId] as const
  const canConfigure = canChangeWorkflow(role, userId, 'CONFIGURE_WORKFLOW', [
    projectScope,
  ])
  const visible = showSaved
    ? workflowDraft(conflict ?? saved, savedColors)
    : draft
  const operations = workflowOperations(saved, draft)
  const colorsChanged = draft.columns.some(
    ({ id }) => draft.colors[id] !== savedColors[id],
  )
  const changed = Boolean(operations.length || colorsChanged)
  const { edges, invalidReturns, emptyMassReturns, massReturnEdges } =
    analyzeWorkflowDraft(visible)
  const invalidGraph = invalidReturns.length > 0 || emptyMassReturns.length > 0
  const column =
    panel.kind === 'column'
      ? visible.columns.find(({ id }) => id === panel.id)
      : undefined
  const edge =
    panel.kind === 'edge'
      ? visible.transitions.find(({ id }) => id === panel.id)
      : undefined
  const selectedColumn =
    column?.id ??
    preview[0]?.sourceId ??
    (panel.kind === 'return' ? panel.id : undefined)
  const selectedEdge = edge?.id ?? focusedEdge?.id
  const counts = new Map<string, number>()
  const transferCounts = new Map<string, number>()
  const retained = new Set(draft.columns.map(({ id }) => id))
  for (const task of tasks) {
    if (!retained.has(task.columnId)) {
      transferCounts.set(
        task.columnId,
        (transferCounts.get(task.columnId) ?? 0) + 1,
      )
    }
    const columnId = visible.moveOnDelete[task.columnId] ?? task.columnId
    counts.set(columnId, (counts.get(columnId) ?? 0) + 1)
  }
  const transfers = saved.columns.filter(({ id }) => transferCounts.has(id))
  const missingTransfer = transfers.some(
    ({ id }) => !retained.has(draft.moveOnDelete[id]),
  )
  const nameOf = (id: string) =>
    visible.columns.find((item) => item.id === id)?.name ?? ''

  useEffect(() => () => request.current?.abort(), [])

  useEffect(() => {
    const open = panel.kind !== 'summary'
    if (window.matchMedia('(max-width: 960px)').matches) {
      if (open) inspector.current?.scrollIntoView({ block: 'start' })
      else if (inspectorWasOpen.current)
        boardSection.current?.scrollIntoView({ block: 'nearest' })
    }
    inspectorWasOpen.current = open
  }, [panel])

  function canManage(sourceId: string, edgeId?: string) {
    return (
      !showSaved &&
      canChangeWorkflow(role, userId, 'MANAGE_COLUMN_PERMISSIONS', [
        projectScope,
        ['COLUMN', sourceId],
        ...(edgeId ? [['TRANSITION', edgeId] as const] : []),
      ])
    )
  }

  function closePanel() {
    setPanel({ kind: 'summary' })
    setPreview([])
  }

  function toggleSavedView() {
    closePanel()
    selectEdge(undefined)
    setShowSaved(!showSaved)
  }

  function openEdge(id: string) {
    if (pending) return
    const edge = edges.find((item) => item.id === id)
    if (!edge) return
    selectEdge(edge)
    setPanel(
      massReturnEdges.has(id)
        ? { kind: 'return', id: edge.sourceId }
        : { kind: 'edge', id },
    )
  }

  function change(
    next: WorkflowDraft,
    nextPanel: Panel = { kind: 'summary' },
    selected?: WorkflowEdge,
  ) {
    setDraft(next)
    if (!conflict) setFeedback(null)
    setPanel(nextPanel)
    setPreview([])
    selectEdge(selected)
  }

  function reset() {
    const current = conflict ?? saved
    setSaved(current)
    setConflict(null)
    setDraft(workflowDraft(current, savedColors))
    setShowSaved(false)
    setFeedback(null)
    selectEdge(undefined)
    closePanel()
  }

  async function save() {
    if (
      request.current ||
      missingTransfer ||
      conflict ||
      invalidGraph ||
      !changed ||
      panel.kind !== 'summary'
    )
      return
    if (operations.length === 0) {
      if (!saveWorkflowColors(colorKey, draft.colors)) {
        setFeedback({
          error: true,
          message: 'Браузер заблокировал сохранение цветов.',
        })
        return
      }
      setSavedColors(draft.colors)
      setFeedback({
        error: false,
        message: 'Цвета сохранены в этом браузере.',
      })
      return
    }
    const controller = new AbortController()
    request.current = controller
    setPending(true)
    setFeedback(null)
    try {
      const current = await getWorkflow(projectId, controller.signal)
      if (JSON.stringify(current) !== JSON.stringify(saved)) {
        setFeedback({
          error: true,
          message:
            'Граф изменился на сервере. Сверьте черновик с сохранённой версией.',
        })
        setConflict(current)
        setShowSaved(true)
        return
      }
      const result = await saveWorkflow(
        projectId,
        operations,
        controller.signal,
      )
      if (controller.signal.aborted) return
      let colorWarning = false
      const colors = colorsForSavedColumns(
        draft.colors,
        draft.columns,
        result.columns,
      )
      if (
        colorsChanged ||
        Object.keys(savedColors).length !== Object.keys(colors).length
      )
        colorWarning = !saveWorkflowColors(colorKey, colors)
      setSaved(result)
      setSavedColors(colors)
      setDraft(workflowDraft(result, colors))
      setFeedback({ error: false, colorWarning, message: 'Граф сохранён.' })
      if (focusedEdge) {
        const savedColumnId = (id: string) =>
          isLocal(id)
            ? result.columns.find(({ name }) => name === nameOf(id))?.id
            : id
        selectEdge(
          result.transitions.find(
            ({ sourceId, targetId }) =>
              sourceId === savedColumnId(focusedEdge.sourceId) &&
              targetId === savedColumnId(focusedEdge.targetId),
          ),
        )
      }
      if (Object.keys(draft.moveOnDelete).length > 0) {
        const fresh = await getBoard(projectId, controller.signal).catch(
          () => undefined,
        )
        if (fresh && !controller.signal.aborted) setTasks(fresh.tasks)
      }
    } catch (error) {
      if (controller.signal.aborted) return
      if (error instanceof ApiError && error.status === 401) {
        setExpired(true)
        return
      }
      const current = await getWorkflow(projectId, controller.signal).catch(
        () => undefined,
      )
      if (controller.signal.aborted) return
      const serverChanged =
        current && JSON.stringify(current) !== JSON.stringify(saved)
      if (serverChanged) setConflict(current)
      if (error instanceof ApiError && error.code === 'COLUMN_NOT_EMPTY') {
        const fresh = await getBoard(projectId, controller.signal).catch(
          () => undefined,
        )
        if (controller.signal.aborted) return
        if (fresh) setTasks(fresh.tasks)
        if (!serverChanged) {
          setShowSaved(false)
          setFeedback({
            error: true,
            message: fresh
              ? 'Граф не сохранён. В удаляемой колонке появились задачи. Счётчики обновлены.'
              : 'В удаляемой колонке появились задачи. Не удалось обновить доску. Повторите сохранение.',
          })
          return
        }
      }
      const invalidReturn =
        error instanceof ApiError && error.code === 'INVALID_RETURN'
      const nameTaken =
        error instanceof ApiError && error.code === 'COLUMN_NAME_ALREADY_EXISTS'
      setFeedback({
        error: true,
        message: invalidReturn
          ? 'Сервер отклонил возврат. Проверьте, что из колонки назначения можно дойти до исходной по обычным переходам.'
          : nameTaken
            ? 'Сервер отклонил название колонки. Проверьте названия в черновике и повторите сохранение.'
            : error instanceof Error
              ? error.message
              : 'Не удалось сохранить граф.',
      })
      setShowSaved(Boolean(serverChanged || (!invalidReturn && !nameTaken)))
    } finally {
      if (!controller.signal.aborted) {
        request.current = null
        setPending(false)
      }
    }
  }

  if (expired) return <Navigate to={loginPathFor(location, true)} replace />

  const columnMode =
    panel.kind === 'add' || panel.kind === 'column' || panel.kind === 'start'
      ? panel.kind
      : undefined
  const transitionMode =
    panel.kind === 'create' || panel.kind === 'edge' || panel.kind === 'return'
      ? panel.kind
      : undefined
  const summaryEdge =
    focusedEdge && visible.transitions.find(({ id }) => id === focusedEdge.id)
  const activeColumnId = column?.id
  const allowedNames =
    summaryEdge &&
    roles
      .filter(
        ({ id, hasAllPermissions }) =>
          hasAllPermissions || summaryEdge.allowedRoleIds?.includes(id),
      )
      .map(({ name }) => name)

  return (
    <div className="workflow-editor" aria-busy={pending}>
      <header className="workflow-heading">
        <div>
          <h1>Граф переходов</h1>
          <p className="subtitle">
            Настройте колонки доски и разрешённые перемещения задач между ними.
          </p>
        </div>
        <div className="workflow-heading-controls">
          {feedback && !feedback.error && (
            <p className="workflow-success" role="status">
              {feedback.message}
            </p>
          )}
          <div className="workflow-actions">
            {!showSaved && (changed || conflict) && (
              <button
                type="button"
                className="secondary"
                disabled={pending}
                onClick={toggleSavedView}
              >
                Показать сохранённый граф
              </button>
            )}
            <button
              type="button"
              className="secondary"
              disabled={
                pending || (!changed && !conflict && panel.kind === 'summary')
              }
              onClick={reset}
            >
              {conflict ? 'Сбросить черновик' : 'Отмена'}
            </button>
            <button
              type="button"
              className="primary"
              disabled={
                pending ||
                showSaved ||
                missingTransfer ||
                Boolean(conflict) ||
                invalidGraph ||
                !changed ||
                panel.kind !== 'summary'
              }
              onClick={() => void save()}
            >
              {pending ? 'Сохраняем…' : 'Сохранить граф'}
            </button>
          </div>
        </div>
      </header>
      {feedback?.error && (
        <p className="workflow-error" role="alert">
          {feedback.message}
        </p>
      )}
      {!showSaved && !conflict && transfers.length > 0 && (
        <div
          className={
            missingTransfer
              ? 'workflow-error workflow-validation'
              : 'workflow-validation'
          }
        >
          {role.hasAllPermissions ? (
            transfers.map(({ id, name }) => (
              <label key={id} className="workflow-field">
                Куда перенести задачи из «{name}» (
                {taskCountLabel(transferCounts.get(id) ?? 0)})
                <select
                  value={draft.moveOnDelete[id] ?? ''}
                  disabled={pending || panel.kind !== 'summary'}
                  onChange={(event) =>
                    change({
                      ...draft,
                      moveOnDelete: {
                        ...draft.moveOnDelete,
                        [id]: event.target.value,
                      },
                    })
                  }
                >
                  <option value="" disabled>
                    Выберите колонку
                  </option>
                  {draft.columns.map((item) => (
                    <option key={item.id} value={item.id}>
                      {item.name}
                    </option>
                  ))}
                </select>
              </label>
            ))
          ) : (
            <p>
              Только администратор может перенести задачи при удалении. Нажмите
              «Отмена», чтобы сбросить черновик, или попросите администратора
              освободить колонки и обновите страницу.
            </p>
          )}
        </div>
      )}
      {!showSaved && invalidGraph && (
        <div className="workflow-error workflow-validation" role="alert">
          <strong>Исправьте возвраты перед сохранением</strong>
          {invalidReturns.length > 0 && (
            <p>
              Из колонки назначения нужно снова иметь возможность дойти до
              исходной по обычным стрелкам. Восстановите этот путь или удалите
              возврат.
            </p>
          )}
          <ul>
            {invalidReturns.map(({ id, sourceId, targetId }) => (
              <li key={id}>
                <button
                  type="button"
                  className="workflow-validation-link"
                  onClick={() => openEdge(id)}
                >
                  Возврат «{nameOf(sourceId)}» → «{nameOf(targetId)}»
                </button>
              </li>
            ))}
            {emptyMassReturns.map((id) => (
              <li key={id}>
                <button
                  type="button"
                  className="workflow-validation-link"
                  onClick={() => setPanel({ kind: 'return', id })}
                >
                  Массовый возврат из «{nameOf(id)}» — нет предыдущих колонок
                </button>
              </li>
            ))}
          </ul>
        </div>
      )}
      {feedback?.colorWarning && (
        <p className="workflow-error" role="alert">
          Браузер заблокировал сохранение цветов. Они видны до перезагрузки
          страницы.
        </p>
      )}
      {showSaved && (
        <div className="workflow-version">
          <p>
            Сохранённый граф доступен для просмотра. Правки остались в
            черновике.
          </p>
          <button
            type="button"
            className="secondary"
            disabled={pending}
            onClick={toggleSavedView}
          >
            Вернуться к редактированию
          </button>
        </div>
      )}
      <div className="workflow-grid">
        <section
          className="panel workflow-board"
          aria-label="Граф колонок"
          ref={boardSection}
        >
          <WorkflowGraph
            toolbar={
              canConfigure &&
              !showSaved && (
                <>
                  <button
                    type="button"
                    className="secondary"
                    disabled={pending}
                    onClick={() => setPanel({ kind: 'add' })}
                  >
                    <Plus size={15} aria-hidden="true" />
                    Добавить колонку
                  </button>
                  <button
                    type="button"
                    className="secondary"
                    disabled={pending || visible.columns.length < 2}
                    onClick={() => setPanel({ kind: 'create' })}
                  >
                    <Plus size={15} aria-hidden="true" />
                    Создать переход
                  </button>
                </>
              )
            }
            workflow={visible}
            edges={edges}
            preview={preview}
            counts={counts}
            selectedColumn={selectedColumn}
            selectedEdge={selectedEdge}
            invalidEdgeIds={new Set(invalidReturns.map(({ id }) => id))}
            onColumn={(id) => {
              if (!pending) {
                selectEdge(undefined)
                setPanel({ kind: 'column', id })
              }
            }}
            onEdge={openEdge}
            onClear={() => {
              if (pending) return
              selectEdge(undefined)
              closePanel()
            }}
          />
        </section>
        <aside
          className="panel workflow-panel"
          aria-label="Настройки графа"
          ref={inspector}
        >
          {panel.kind !== 'summary' && (
            <button
              type="button"
              className="workflow-text-button workflow-back-to-graph"
              onClick={() =>
                boardSection.current?.scrollIntoView({ block: 'start' })
              }
            >
              К графу
            </button>
          )}
          {columnMode ? (
            <>
              <WorkflowColumnsEditor
                key={panel.kind + (activeColumnId ?? '')}
                mode={columnMode}
                column={column}
                draft={visible}
                count={counts.get(activeColumnId ?? '') ?? 0}
                canConfigure={canConfigure && !showSaved}
                admin={role.hasAllPermissions}
                disabled={pending}
                change={(next) => change(next)}
                close={closePanel}
              />
              {column && canConfigure && !showSaved && (
                <button
                  className="secondary workflow-return-action"
                  type="button"
                  disabled={pending}
                  onClick={() => setPanel({ kind: 'return', id: column.id })}
                >
                  Настроить возврат
                </button>
              )}
            </>
          ) : transitionMode ? (
            <WorkflowTransitionsEditor
              key={panel.kind + ('id' in panel ? (panel.id ?? '') : '')}
              mode={transitionMode}
              draft={visible}
              edge={edge}
              initialSource={
                edge?.sourceId ??
                (panel.kind === 'return' ? panel.id : undefined)
              }
              roles={roles}
              projectId={projectId}
              canConfigure={canConfigure && !showSaved}
              canManage={canManage}
              disabled={pending}
              change={(next, id) =>
                change(
                  next,
                  { kind: 'summary' },
                  next.transitions.find((item) => item.id === id),
                )
              }
              close={closePanel}
              onPreview={setPreview}
            />
          ) : (
            <div className="workflow-summary">
              <header>
                <h2>Настройки графа</h2>
                <p className="muted">
                  {canConfigure && !showSaved
                    ? 'Выберите действие или колонку на графе.'
                    : 'Граф доступен для просмотра.'}
                </p>
              </header>
              <section>
                <h3>Стартовая колонка</h3>
                <p className="workflow-start-name">
                  {nameOf(visible.startColumnId)}
                </p>
                {canConfigure && !showSaved && (
                  <button
                    type="button"
                    className="secondary"
                    disabled={pending}
                    onClick={() => setPanel({ kind: 'start' })}
                  >
                    Изменить стартовую
                  </button>
                )}
              </section>
              <section>
                <h3>Сводка графа</h3>
                <p>
                  Колонки — {visible.columns.length} · Переходы — {edges.length}
                </p>
                <p className="muted">
                  Новые задачи автоматически попадают в стартовую колонку.
                </p>
              </section>
              {canConfigure && !showSaved && (
                <button
                  type="button"
                  className="secondary workflow-return-action"
                  disabled={pending || visible.columns.length < 2}
                  onClick={() => setPanel({ kind: 'return' })}
                >
                  Настроить возврат
                </button>
              )}
              {summaryEdge && (
                <section className="workflow-transition-summary">
                  <h3>
                    {nameOf(summaryEdge.sourceId)} →{' '}
                    {nameOf(summaryEdge.targetId)}
                  </h3>
                  <p className="muted">Разрешённые роли</p>
                  <p>{allowedNames?.join(', ') || 'Нет разрешённых ролей'}</p>
                </section>
              )}
            </div>
          )}
        </aside>
      </div>
      {changed && (
        <p className="muted workflow-footer">
          Изменения графа применятся после сохранения.
        </p>
      )}
    </div>
  )
}
