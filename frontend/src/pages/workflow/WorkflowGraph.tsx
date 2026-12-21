import { useEffect, useId, useRef, useState, type ReactNode } from 'react'
import type { WorkflowEdge } from '../../api/workflow'
import { defaultColumnColor } from './workflowColors'
import type { WorkflowDraft } from './workflowDraft'

const taskPlural = new Intl.PluralRules('ru')

export function taskCountLabel(count: number) {
  const form = taskPlural.select(count)
  return `${count} ${form === 'one' ? 'задача' : form === 'few' ? 'задачи' : 'задач'}`
}

const nodeHeight = 110

type Point = { x: number; y: number; row: number }

export function workflowGraphLayout(canvasWidth: number, columnIds: string[]) {
  const compact = canvasWidth < 540
  const perRow = compact ? 2 : 3
  const margin = compact ? 16 : 30
  const gap = compact ? 32 : 40
  const rowHeight = compact ? 194 : 225
  const width = (canvasWidth - margin * 2 - gap * (perRow - 1)) / perRow
  const rows = Math.ceil(columnIds.length / perRow)
  const height = compact
    ? (rows - 1) * rowHeight + 234
    : Math.max(510, rows * rowHeight + 44)
  const positions = new Map(
    columnIds.map((id, index) => {
      const row = Math.floor(index / perRow)
      const slot = index % perRow
      const rowSize = Math.min(perRow, columnIds.length - row * perRow)
      const column =
        row % 2 === 0
          ? slot
          : perRow - 1 - (rowSize === 2 ? slot * (perRow - 1) : slot)
      return [
        id,
        { x: margin + column * (width + gap), y: 48 + row * rowHeight, row },
      ]
    }),
  )
  return { compact, gap, width, height, positions }
}

function route(
  source: Point,
  target: Point,
  width: number,
  gap: number,
  kind: WorkflowEdge['kind'],
  index: number,
  canvasWidth: number,
  reciprocal: boolean,
) {
  const sameRow = source.row === target.row
  const center = (node: Point) => node.x + width / 2
  const right = target.x > source.x
  const vertical = target.y > source.y
  if (
    sameRow &&
    kind === 'FORWARD' &&
    Math.abs(source.x - target.x) <= width + gap + 1
  ) {
    const y = source.y + nodeHeight / 2 + (reciprocal ? (right ? -9 : 9) : 0)
    return `M ${right ? source.x + width : source.x} ${y} H ${right ? target.x - 4 : target.x + width + 4}`
  }
  if (sameRow) {
    const y = source.y + nodeHeight
    const lane = y + 22 + (index % 5) * 11
    return `M ${center(source)} ${y} V ${lane} H ${center(target)} V ${y + 4}`
  }
  const start = center(source)
  const end = center(target)
  if (Math.abs(source.row - target.row) === 1) {
    const sy = vertical ? source.y + nodeHeight : source.y
    const ty = vertical ? target.y - 4 : target.y + nodeHeight + 4
    const offset = reciprocal
      ? vertical
        ? -9
        : 9
      : kind === 'BACKWARD'
        ? 13
        : 0
    const lane = (sy + ty) / 2 + ((index % 3) - 1) * 13
    return `M ${start + offset} ${sy} V ${lane} H ${end + offset} V ${ty}`
  }
  const outside = start + end < canvasWidth ? 10 : canvasWidth - 10
  const sy = source.y + nodeHeight
  const ty = target.y + nodeHeight
  const lane = 20 + (index % 5) * 11
  return `M ${start} ${sy} V ${sy + lane} H ${outside} V ${ty + lane} H ${end} V ${ty + 4}`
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
  const [zoom, setZoom] = useState(100)
  const marker = useId()
  useEffect(() => {
    const container = viewport.current
    if (!container) return
    const observer = new ResizeObserver(([entry]) =>
      setCanvasWidth(Math.max(260, Math.floor(entry.contentRect.width))),
    )
    observer.observe(container)
    return () => observer.disconnect()
  }, [])
  const { compact, gap, width, height, positions } = workflowGraphLayout(
    canvasWidth,
    workflow.columns.map(({ id }) => id),
  )
  const names = new Map(workflow.columns.map(({ id, name }) => [id, name]))
  const previewPairs = new Set(
    preview.map(({ sourceId, targetId }) =>
      JSON.stringify([sourceId, targetId]),
    ),
  )
  const lines = [
    ...edges.filter(
      ({ sourceId, targetId }) =>
        !previewPairs.has(JSON.stringify([sourceId, targetId])),
    ),
    ...preview,
  ]
  const pairs = new Set(
    lines.map(({ sourceId, targetId }) => JSON.stringify([sourceId, targetId])),
  )

  return (
    <>
      <div className="workflow-toolbar">
        {toolbar}
        <label className="workflow-zoom">
          Масштаб
          <select
            value={zoom}
            onChange={(event) => setZoom(Number(event.target.value))}
          >
            {[75, 100, 125, 150].map((value) => (
              <option key={value} value={value}>
                {value}%
              </option>
            ))}
          </select>
        </label>
      </div>
      <div className="workflow-viewport" ref={viewport} data-compact={compact}>
        <div
          className="workflow-canvas"
          style={{ width: canvasWidth, height, zoom: zoom / 100 }}
          onClick={(event) => {
            if (event.target === event.currentTarget) onClear()
          }}
        >
          <svg
            width={canvasWidth}
            height={height}
            className="workflow-edges"
            aria-label="Переходы между колонками"
          >
            <defs>
              {['normal', 'active', 'invalid'].map((state) => (
                <marker
                  key={state}
                  id={`${marker}-${state}`}
                  markerWidth="8"
                  markerHeight="8"
                  refX="7"
                  refY="4"
                  orient="auto"
                  markerUnits="userSpaceOnUse"
                >
                  <path
                    className={`workflow-arrow-${state}`}
                    d="M 1 1 L 7 4 L 1 7"
                  />
                </marker>
              ))}
            </defs>
            {lines.map((edge, index) => {
              const source = positions.get(edge.sourceId)
              const target = positions.get(edge.targetId)
              if (!source || !target) return null
              const isPreview = preview.includes(edge)
              const active = isPreview || edge.id === selectedEdge
              const invalid = invalidEdgeIds.has(edge.id)
              const d = route(
                source,
                target,
                width,
                gap,
                edge.kind,
                index,
                canvasWidth,
                pairs.has(JSON.stringify([edge.targetId, edge.sourceId])),
              )
              const label = `${edge.kind === 'BACKWARD' ? 'Возврат' : 'Переход'} ${names.get(edge.sourceId)} → ${names.get(edge.targetId)}${invalid ? '. Путь возврата разорван' : ''}`
              const badge =
                isPreview && edge === preview[0]
                  ? preview.length > 1
                    ? 'Массовый возврат'
                    : 'Новый переход'
                  : ''
              const labelX = (source.x + target.x + width) / 2
              const labelY =
                source.row === target.row
                  ? source.y + nodeHeight + 20
                  : (source.y + target.y + nodeHeight) / 2 - 9
              return (
                <g
                  key={edge.id}
                  className="workflow-edge"
                  data-active={active}
                  data-invalid={invalid}
                  data-preview={isPreview}
                  data-return={edge.kind === 'BACKWARD'}
                  role={isPreview ? undefined : 'button'}
                  aria-label={isPreview ? undefined : label}
                  aria-pressed={isPreview ? undefined : active}
                  tabIndex={isPreview ? undefined : 0}
                  onClick={isPreview ? undefined : () => onEdge(edge.id)}
                  onKeyDown={(event) => {
                    if (
                      !isPreview &&
                      (event.key === 'Enter' || event.key === ' ')
                    ) {
                      event.preventDefault()
                      onEdge(edge.id)
                    }
                  }}
                >
                  <title>{label}</title>
                  {!isPreview && <path className="workflow-edge-hit" d={d} />}
                  <path
                    className="workflow-edge-line"
                    d={d}
                    markerEnd={`url(#${marker}-${invalid ? 'invalid' : active ? 'active' : 'normal'})`}
                  />
                  {badge && (
                    <text
                      className="workflow-edge-label"
                      x={labelX}
                      y={labelY}
                      textAnchor="middle"
                      aria-hidden="true"
                    >
                      {badge}
                    </text>
                  )}
                </g>
              )
            })}
          </svg>
          {workflow.columns.map(({ id, name }, index) => {
            const point = positions.get(id)!
            const isStart = id === workflow.startColumnId
            return (
              <button
                type="button"
                key={id}
                className="workflow-node"
                aria-pressed={selectedColumn === id}
                style={{
                  left: point.x,
                  top: point.y,
                  width,
                  height: nodeHeight,
                }}
                title={name}
                onClick={() => onColumn(id)}
              >
                {isStart && (
                  <span className="workflow-start-badge">
                    Стартовая колонка
                  </span>
                )}
                <span
                  className="workflow-node-color"
                  style={{
                    backgroundColor:
                      workflow.colors[id] ?? defaultColumnColor(index),
                  }}
                />
                <strong>{name}</strong>
                <span>
                  {isStart ? 'Стартовая колонка' : 'Этап жизненного цикла'}
                </span>
                <small>{taskCountLabel(counts.get(id) ?? 0)}</small>
              </button>
            )
          })}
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
