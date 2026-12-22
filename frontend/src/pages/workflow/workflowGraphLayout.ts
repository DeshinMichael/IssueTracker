import type { WorkflowEdge } from '../../api/workflow'

export const columnCardHeight = 110

type Point = { x: number; y: number; row: number }
type Anchor = { x: number; y: number }
type Side = 'top' | 'right' | 'bottom' | 'left'
type Direction = 1 | -1

type EdgeRoute =
  | { kind: 'straight'; direction: Direction; offset: number }
  | { kind: 'below'; depth: number }
  | { kind: 'between'; direction: Direction; offset: number; shift: number }
  | { kind: 'outside'; x: number; depth: number }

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

export function transitionRouting(
  source: Point,
  target: Point,
  {
    canvasWidth,
    width,
    gap,
    kind,
    index,
    reciprocal,
  }: {
    canvasWidth: number
    width: number
    gap: number
    kind: WorkflowEdge['kind']
    index: number
    reciprocal: boolean
  },
): { sourceSide: Side; targetSide: Side; route: EdgeRoute } {
  if (source.row === target.row) {
    if (
      kind === 'FORWARD' &&
      Math.abs(source.x - target.x) <= width + gap + 1
    ) {
      const right = target.x > source.x
      return {
        sourceSide: right ? 'right' : 'left',
        targetSide: right ? 'left' : 'right',
        route: {
          kind: 'straight',
          direction: right ? 1 : -1,
          offset: reciprocal ? (right ? -9 : 9) : 0,
        },
      }
    }
    return {
      sourceSide: 'bottom',
      targetSide: 'bottom',
      route: { kind: 'below', depth: 22 + (index % 5) * 11 },
    }
  }

  if (Math.abs(source.row - target.row) === 1) {
    const down = target.y > source.y
    return {
      sourceSide: down ? 'bottom' : 'top',
      targetSide: down ? 'top' : 'bottom',
      route: {
        kind: 'between',
        direction: down ? 1 : -1,
        offset: reciprocal ? (down ? -9 : 9) : kind === 'BACKWARD' ? 13 : 0,
        shift: ((index % 3) - 1) * 13,
      },
    }
  }

  // Transitions spanning more than one row go around the outside of the cards.
  const outside =
    source.x + target.x + width < canvasWidth ? 10 : canvasWidth - 10
  return {
    sourceSide: 'bottom',
    targetSide: 'bottom',
    route: { kind: 'outside', x: outside, depth: 20 + (index % 5) * 11 },
  }
}

export function workflowEdgePath(
  route: EdgeRoute,
  source: Anchor,
  target: Anchor,
) {
  switch (route.kind) {
    case 'straight':
      return (
        'M ' +
        source.x +
        ' ' +
        (source.y + route.offset) +
        ' H ' +
        (target.x - route.direction * 4)
      )
    case 'below':
      return (
        'M ' +
        source.x +
        ' ' +
        source.y +
        ' V ' +
        (source.y + route.depth) +
        ' H ' +
        target.x +
        ' V ' +
        (target.y + 4)
      )
    case 'between': {
      const endY = target.y - route.direction * 4
      const lane = (source.y + endY) / 2 + route.shift
      return (
        'M ' +
        (source.x + route.offset) +
        ' ' +
        source.y +
        ' V ' +
        lane +
        ' H ' +
        (target.x + route.offset) +
        ' V ' +
        endY
      )
    }
    case 'outside':
      return (
        'M ' +
        source.x +
        ' ' +
        source.y +
        ' V ' +
        (source.y + route.depth) +
        ' H ' +
        route.x +
        ' V ' +
        (target.y + route.depth) +
        ' H ' +
        target.x +
        ' V ' +
        (target.y + 4)
      )
  }
}
