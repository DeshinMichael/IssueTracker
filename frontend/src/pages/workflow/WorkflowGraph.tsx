import {
  BaseEdge,
  Handle,
  Position,
  ReactFlow,
  type Edge,
  type EdgeProps,
  type Node,
  type NodeProps,
  type Viewport,
} from '@xyflow/react'
import '@xyflow/react/dist/style.css'
import { useEffect, useId, useRef, useState, type ReactNode } from 'react'
import type { WorkflowEdge } from '../../api/workflow'
import { defaultColumnColor } from './workflowColors'
import type { WorkflowDraft } from './workflowDraft'
import {
  columnCardHeight,
  transitionRouting,
  workflowEdgePath,
  workflowGraphLayout,
} from './workflowGraphLayout'

const taskPlural = new Intl.PluralRules('ru')

export function taskCountLabel(count: number) {
  const form = taskPlural.select(count)
  return (
    count +
    ' ' +
    (form === 'one' ? 'задача' : form === 'few' ? 'задачи' : 'задач')
  )
}

const scales = [75, 100, 125, 150]
const markerStates = ['normal', 'active', 'invalid']

type ColumnNode = Node<
  {
    name: string
    color: string
    count: number
    isStart: boolean
    onSelect: (id: string) => void
  },
  'workflowColumn'
>

type TransitionEdge = Edge<
  {
    route: Parameters<typeof workflowEdgePath>[0]
    label: string
    badge: string
    badgeX: number
    badgeY: number
    preview: boolean
    invalid: boolean
    isReturn: boolean
    onSelect: (id: string) => void
  },
  'workflowTransition'
>

const columnSides = [
  Position.Top,
  Position.Right,
  Position.Bottom,
  Position.Left,
]

function WorkflowColumnNode({ id, data, selected }: NodeProps<ColumnNode>) {
  return (
    <>
      {columnSides.map((position) => (
        <Handle
          key={position}
          className="workflow-handle"
          id={position}
          type="source"
          position={position}
          isConnectable={false}
        />
      ))}
      {columnSides.map((position) => (
        <Handle
          key={position}
          className="workflow-handle"
          id={position}
          type="target"
          position={position}
          isConnectable={false}
        />
      ))}
      <button
        type="button"
        className="workflow-node"
        aria-pressed={selected ?? false}
        title={data.name}
        onClick={() => data.onSelect(id)}
      >
        {data.isStart && (
          <span className="workflow-start-badge">Стартовая колонка</span>
        )}
        <span
          className="workflow-node-color"
          style={{ backgroundColor: data.color }}
        />
        <strong>{data.name}</strong>
        <span>
          {data.isStart ? 'Стартовая колонка' : 'Этап жизненного цикла'}
        </span>
        <small>{taskCountLabel(data.count)}</small>
      </button>
    </>
  )
}

function WorkflowTransitionEdge({
  id,
  sourceX,
  sourceY,
  targetX,
  targetY,
  markerEnd,
  selected,
  data,
}: EdgeProps<TransitionEdge>) {
  if (!data) return null
  const path = workflowEdgePath(
    data.route,
    { x: sourceX, y: sourceY },
    { x: targetX, y: targetY },
  )
  const select = data.preview ? undefined : () => data.onSelect(id)
  return (
    <g
      className="workflow-edge"
      data-active={selected || data.preview}
      data-invalid={data.invalid}
      data-preview={data.preview}
      data-return={data.isReturn}
      role={select ? 'button' : undefined}
      aria-label={select ? data.label : undefined}
      aria-pressed={select ? Boolean(selected) : undefined}
      tabIndex={select ? 0 : undefined}
      onClick={select}
      onKeyDown={(event) => {
        if (select && (event.key === 'Enter' || event.key === ' ')) {
          event.preventDefault()
          select()
        }
      }}
    >
      <title>{data.label}</title>
      <BaseEdge
        id={id}
        path={path}
        className="workflow-edge-line"
        markerEnd={markerEnd}
        interactionWidth={data.preview ? 0 : 16}
      />
      {data.badge && (
        <text
          className="workflow-edge-label"
          x={data.badgeX}
          y={data.badgeY}
          textAnchor="middle"
          aria-hidden="true"
        >
          {data.badge}
        </text>
      )}
    </g>
  )
}

const nodeTypes = { workflowColumn: WorkflowColumnNode }
const edgeTypes = { workflowTransition: WorkflowTransitionEdge }

function transitionKey(source: string, target: string) {
  return JSON.stringify([source, target])
}

export function WorkflowGraph({
  toolbar,
  workflow,
  edges,
  preview,
  counts,
  selectedColumn,
  selectedEdge,
  invalidEdgeIds,
  onColumn,
  onEdge,
  onClear,
}: {
  toolbar: ReactNode
  workflow: WorkflowDraft
  edges: WorkflowEdge[]
  preview: WorkflowEdge[]
  counts: Map<string, number>
  selectedColumn?: string
  selectedEdge?: string
  invalidEdgeIds: ReadonlySet<string>
  onColumn: (id: string) => void
  onEdge: (id: string) => void
  onClear: () => void
}) {
  const viewport = useRef<HTMLDivElement>(null)
  const [canvasWidth, setCanvasWidth] = useState(580)
  const [view, setView] = useState<Viewport>({ x: 0, y: 0, zoom: 1 })
  const marker = useId()
  useEffect(() => {
    const container = viewport.current
    if (!container) return
    const resize = new ResizeObserver(([entry]) =>
      setCanvasWidth(Math.max(260, Math.floor(entry.contentRect.width))),
    )
    resize.observe(container)
    return () => resize.disconnect()
  }, [])

  const layout = workflowGraphLayout(
    canvasWidth,
    workflow.columns.map(({ id }) => id),
  )
  const names = new Map(workflow.columns.map(({ id, name }) => [id, name]))
  const nodes: ColumnNode[] = workflow.columns.map(({ id, name }, index) => {
    const { x, y } = layout.positions.get(id)!
    return {
      id,
      position: { x, y },
      type: 'workflowColumn',
      selected: selectedColumn === id,
      initialWidth: layout.width,
      initialHeight: columnCardHeight,
      style: { width: layout.width, height: columnCardHeight },
      data: {
        name,
        color: workflow.colors[id] ?? defaultColumnColor(index),
        count: counts.get(id) ?? 0,
        isStart: id === workflow.startColumnId,
        onSelect: onColumn,
      },
    }
  })
  const previewPairs = new Set(
    preview.map(({ sourceId, targetId }) => transitionKey(sourceId, targetId)),
  )
  const visible = [
    ...edges.filter(
      ({ sourceId, targetId }) =>
        !previewPairs.has(transitionKey(sourceId, targetId)),
    ),
    ...preview,
  ]
  const visiblePairs = new Set(
    visible.map(({ sourceId, targetId }) => transitionKey(sourceId, targetId)),
  )
  const transitions: TransitionEdge[] = visible.flatMap((edge, index) => {
    const source = layout.positions.get(edge.sourceId)
    const target = layout.positions.get(edge.targetId)
    if (!source || !target) return []
    const { sourceSide, targetSide, route } = transitionRouting(
      source,
      target,
      {
        canvasWidth,
        width: layout.width,
        gap: layout.gap,
        kind: edge.kind,
        index,
        reciprocal: visiblePairs.has(
          transitionKey(edge.targetId, edge.sourceId),
        ),
      },
    )
    const isPreview = preview.includes(edge)
    const selected = edge.id === selectedEdge
    const invalid = invalidEdgeIds.has(edge.id)
    const isReturn = edge.kind === 'BACKWARD'
    const label =
      (isReturn ? 'Возврат ' : 'Переход ') +
      names.get(edge.sourceId) +
      ' → ' +
      names.get(edge.targetId) +
      (invalid ? '. Путь возврата разорван' : '')
    return [
      {
        id: edge.id,
        type: 'workflowTransition',
        source: edge.sourceId,
        target: edge.targetId,
        sourceHandle: sourceSide,
        targetHandle: targetSide,
        selected,
        ariaRole: 'presentation',
        markerEnd:
          marker +
          '-' +
          (invalid ? 'invalid' : selected || isPreview ? 'active' : 'normal'),
        data: {
          route,
          label,
          badge:
            isPreview && edge === preview[0]
              ? preview.length > 1
                ? 'Массовый возврат'
                : 'Новый переход'
              : '',
          badgeX: (source.x + target.x + layout.width) / 2,
          badgeY:
            source.row === target.row
              ? source.y + columnCardHeight + 20
              : (source.y + target.y + columnCardHeight) / 2 - 9,
          preview: isPreview,
          invalid,
          isReturn,
          onSelect: onEdge,
        },
      },
    ]
  })

  return (
    <>
      <div className="workflow-toolbar">
        {toolbar}
        <label className="workflow-zoom">
          Масштаб
          <select
            value={Math.round(view.zoom * 100)}
            onChange={(event) =>
              setView({ x: 0, y: 0, zoom: Number(event.target.value) / 100 })
            }
          >
            {scales.map((value) => (
              <option key={value} value={value}>
                {value}%
              </option>
            ))}
          </select>
        </label>
      </div>
      <div
        className="workflow-viewport"
        ref={viewport}
        data-compact={layout.compact}
      >
        <div
          className="workflow-canvas"
          style={{
            width: canvasWidth * view.zoom,
            height: layout.height * view.zoom,
          }}
        >
          <svg
            width="0"
            height="0"
            className="workflow-marker-definitions"
            aria-hidden="true"
          >
            <defs>
              {markerStates.map((state) => (
                <marker
                  key={state}
                  id={marker + '-' + state}
                  markerWidth="8"
                  markerHeight="8"
                  refX="7"
                  refY="4"
                  orient="auto"
                  markerUnits="userSpaceOnUse"
                >
                  <path
                    className={'workflow-arrow-' + state}
                    d="M 1 1 L 7 4 L 1 7"
                  />
                </marker>
              ))}
            </defs>
          </svg>
          <ReactFlow
            nodes={nodes}
            edges={transitions}
            nodeTypes={nodeTypes}
            edgeTypes={edgeTypes}
            viewport={view}
            onViewportChange={setView}
            minZoom={0.75}
            maxZoom={1.5}
            nodesDraggable={false}
            nodesConnectable={false}
            nodesFocusable={false}
            edgesReconnectable={false}
            edgesFocusable={false}
            elementsSelectable={false}
            elevateNodesOnSelect={false}
            deleteKeyCode={null}
            panOnDrag={false}
            panActivationKeyCode={null}
            zoomOnScroll={false}
            zoomOnPinch={false}
            zoomOnDoubleClick={false}
            zoomActivationKeyCode={null}
            preventScrolling={false}
            onPaneClick={onClear}
            aria-label="Граф переходов между колонками"
          />
        </div>
      </div>
      <div className="workflow-legend">
        <span>
          <i className="workflow-legend-start" />
          Стартовая колонка
        </span>
        <span>
          <i />
          Разрешённый переход
        </span>
        <span>
          <i className="workflow-legend-selected" />
          Выбранный переход
        </span>
        {preview.length > 0 && (
          <span>
            <i className="workflow-legend-preview" />
            Предпросмотр
          </span>
        )}
      </div>
    </>
  )
}
