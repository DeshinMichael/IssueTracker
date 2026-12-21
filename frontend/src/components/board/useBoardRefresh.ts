import { useCallback, useEffect, useRef, useState } from 'react'
import { refreshBoard, type Board } from '../../api/projects'
import { ApiError } from '../../api/request'
import type { TaskCardData } from '../../api/tasks'
import { features } from '../../app/features'

type BoardResult =
  | { status: 'loading' }
  | { status: 'ready'; data: Board; warning?: string }
  | { status: 'error'; error: unknown }
  | { status: 'closed' }
  | { status: 'expired' }

export function useBoardRefresh(
  projectId: string,
  query: string,
  userId?: string,
) {
  const scheduleRefresh = features.find(
    ({ scheduleBoardRefresh }) => scheduleBoardRefresh,
  )?.scheduleBoardRefresh
  const enrichBoard = features.find(
    ({ enrichBoard }) => enrichBoard,
  )?.enrichBoard
  const scope = JSON.stringify([projectId, query])
  const [resolvedScope, setResolvedScope] = useState(scope)
  const [result, setResult] = useState<BoardResult>({ status: 'loading' })
  const refresh = useRef<(updatedTask?: TaskCardData) => void>(() => {})
  const refreshNow = useCallback(
    (updatedTask?: TaskCardData) => refresh.current(updatedTask),
    [],
  )

  useEffect(() => {
    let snapshot: Board | undefined
    let etag: string | null = null
    let active: AbortController | undefined
    let stopped = false
    const schedule = scheduleRefresh?.({ check: () => void check(), pause })

    function pause() {
      schedule?.cancel()
      active?.abort()
      active = undefined
    }

    async function check() {
      if (stopped || (schedule && !schedule.ready())) return
      pause()
      const request = new AbortController()
      active = request
      try {
        const response = await refreshBoard(
          projectId,
          etag,
          request.signal,
          query,
        )
        if (request.signal.aborted) return
        if (response) {
          const board =
            enrichBoard && userId
              ? await enrichBoard(response.board, userId, request.signal)
              : response.board
          if (request.signal.aborted) return
          snapshot = board
          etag = response.etag
        }
        const board = snapshot
        if (board) {
          setResolvedScope(scope)
          setResult((previous) =>
            previous.status === 'ready' &&
            previous.data === board &&
            !previous.warning
              ? previous
              : { status: 'ready', data: board },
          )
        }
      } catch (error) {
        if (request.signal.aborted) return
        setResolvedScope(scope)
        if (error instanceof ApiError && error.status === 401) {
          stopped = true
          setResult({ status: 'expired' })
        } else if (
          error instanceof ApiError &&
          (error.status === 403 || error.status === 404)
        ) {
          stopped = true
          setResult({ status: 'closed' })
        } else if (snapshot) {
          const warning =
            error instanceof Error
              ? error.message
              : 'Не удалось обновить доску.'
          setResult({ status: 'ready', data: snapshot, warning })
        } else {
          setResult({ status: 'error', error })
        }
      } finally {
        if (active === request) {
          active = undefined
          if (!stopped) schedule?.afterRequest()
        }
      }
    }

    if (!query)
      setResult((previous) =>
        previous.status === 'ready' ? previous : { status: 'loading' },
      )
    refresh.current = (updatedTask) => {
      if (stopped) return
      if (
        updatedTask &&
        snapshot?.tasks.some(({ id }) => id === updatedTask.id)
      ) {
        snapshot = {
          ...snapshot,
          tasks: snapshot.tasks.map((task) =>
            task.id === updatedTask.id ? updatedTask : task,
          ),
        }
        // The modified snapshot is no longer the representation identified by this ETag.
        etag = null
        setResult({ status: 'ready', data: snapshot })
      }
      void check()
    }
    void check()
    return () => {
      stopped = true
      pause()
      schedule?.dispose()
      refresh.current = () => {}
    }
  }, [projectId, query, scope, userId, scheduleRefresh, enrichBoard])

  return { result, refreshing: scope !== resolvedScope, refreshNow }
}
