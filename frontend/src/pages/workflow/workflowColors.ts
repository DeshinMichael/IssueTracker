import type { Column } from '../../api/projects'
import { isRecord } from '../../api/request'

export const columnColors = [
  ['#747d92', 'Серый'],
  ['#50596c', 'Графитовый'],
  ['#6054ed', 'Фиолетовый'],
  ['#bb7b21', 'Янтарный'],
  ['#15836b', 'Зелёный'],
] as const

export type WorkflowColors = Record<string, string>

export function defaultColumnColor(index: number) {
  return columnColors[1 + (index % 4)][0]
}

export function loadWorkflowColors(key: string): WorkflowColors {
  try {
    const data: unknown = JSON.parse(localStorage.getItem(key) ?? '{}')
    return isRecord(data)
      ? Object.fromEntries(
          Object.entries(data).filter((entry): entry is [string, string] =>
            columnColors.some(([color]) => entry[1] === color),
          ),
        )
      : {}
  } catch {
    return {}
  }
}

export function saveWorkflowColors(key: string, colors: WorkflowColors) {
  try {
    localStorage.setItem(key, JSON.stringify(colors))
    return true
  } catch {
    return false
  }
}

export function colorsForSavedColumns(
  colors: WorkflowColors,
  draftColumns: Column[],
  savedColumns: Column[],
) {
  const savedIds = new Set(savedColumns.map(({ id }) => id))
  const idsByName = new Map(savedColumns.map(({ id, name }) => [name, id]))
  const result: WorkflowColors = {}
  for (const { id, name } of draftColumns) {
    const color = colors[id]
    if (!color) continue
    const savedId = savedIds.has(id) ? id : idsByName.get(name)
    if (savedId) result[savedId] = color
  }
  return result
}
