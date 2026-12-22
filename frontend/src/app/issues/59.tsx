import '../../styles/board-refresh.css'
import type { Feature } from '../features'

const refreshInterval = 7000

const scheduleBoardRefresh: NonNullable<Feature['scheduleBoardRefresh']> = ({
  check,
  pause,
}) => {
  let timer: ReturnType<typeof setTimeout> | undefined
  function cancel() {
    clearTimeout(timer)
    timer = undefined
  }
  function visibilityChanged() {
    if (document.hidden) pause()
    else check()
  }
  document.addEventListener('visibilitychange', visibilityChanged)
  return {
    ready: () => !document.hidden,
    afterRequest() {
      if (!document.hidden) timer = setTimeout(check, refreshInterval)
    },
    cancel,
    dispose() {
      cancel()
      document.removeEventListener('visibilitychange', visibilityChanged)
    },
  }
}

export default { scheduleBoardRefresh } satisfies Feature
