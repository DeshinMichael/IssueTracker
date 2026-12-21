import { useEffect, useRef, useState } from 'react'
import type { Board } from '../../api/projects'
import { ApiError } from '../../api/request'
import { moveTask, type TaskCardData } from '../../api/tasks'
import { moveRestriction } from './moveRestriction'

export interface PendingTaskMove {
  task: TaskCardData
  targetId: string
}

function moveError(error: unknown) {
  if (!(error instanceof ApiError)) return 'Не удалось перенести задачу.'
  switch (error.code) {
    case 'FORBIDDEN':
      return 'У вас нет прав на этот перенос.'
    case 'TRANSITION_NOT_ALLOWED':
      return 'Между этими колонками нет разрешённого перехода.'
    case 'CONFLICT_STATE':
      return 'Задача уже перемещена. Проверьте её колонку.'
    default:
      return error.message
  }
}

export function useTaskMove(reloadBoard: (updatedTask?: TaskCardData) => void) {
  const [pending, setPending] = useState<PendingTaskMove | null>(null)
  const [error, setError] = useState('')
  const request = useRef<AbortController | null>(null)

  useEffect(() => () => request.current?.abort(), [])

  async function move(board: Board, task: TaskCardData, targetId: string) {
    if (request.current || moveRestriction(board, task, targetId)) return

    const controller = new AbortController()
    request.current = controller
    setError('')
    setPending({ task, targetId })
    let updatedTask: TaskCardData | undefined
    try {
      updatedTask = await moveTask(
        board.project.id,
        task,
        targetId,
        controller.signal,
      )
    } catch (error) {
      if (!controller.signal.aborted) setError(moveError(error))
    } finally {
      if (!controller.signal.aborted) {
        reloadBoard(updatedTask)
        setPending(null)
        request.current = null
      }
    }
  }

  return { move, pending, error }
}
