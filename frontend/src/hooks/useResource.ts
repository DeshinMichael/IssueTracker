import { useEffect, useState } from 'react'

type Result<T> =
  | { status: 'loading' }
  | { status: 'ready'; data: T }
  | { status: 'error'; error: unknown }

export function useResource<T>(load: (signal: AbortSignal) => Promise<T>) {
  const [result, setResult] = useState<Result<T>>({ status: 'loading' })
  const [attempt, setAttempt] = useState(0)
  useEffect(() => {
    const controller = new AbortController()
    setResult({ status: 'loading' })
    load(controller.signal)
      .then((data) => {
        if (!controller.signal.aborted) setResult({ status: 'ready', data })
      })
      .catch((error: unknown) => {
        if (!controller.signal.aborted) setResult({ status: 'error', error })
      })
    return () => controller.abort()
  }, [load, attempt])
  return { result, retry: () => setAttempt((current) => current + 1) }
}
