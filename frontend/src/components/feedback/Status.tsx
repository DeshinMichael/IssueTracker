import { LoaderCircle, TriangleAlert } from 'lucide-react'
export function Status({
  message,
  retry,
}: {
  message: string
  retry?: () => void
}) {
  return (
    <div className="status" role={retry ? 'alert' : 'status'}>
      {retry ? <TriangleAlert /> : <LoaderCircle className="spin" />}
      <p>{message}</p>
      {retry && (
        <button className="secondary" onClick={retry}>
          Повторить
        </button>
      )}
    </div>
  )
}
