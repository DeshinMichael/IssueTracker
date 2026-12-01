import { Columns3 } from 'lucide-react'
import { useId, type ReactNode } from 'react'

export function AuthPanel({
  title,
  children,
}: {
  title: string
  children: ReactNode
}) {
  const titleId = useId()

  return (
    <main className="auth-page">
      <section className="panel auth-panel" aria-labelledby={titleId}>
        <div className="auth-brand">
          <span className="tile" aria-hidden="true">
            <Columns3 />
          </span>
          IssueTracker
        </div>
        <h1 id={titleId}>{title}</h1>
        {children}
      </section>
    </main>
  )
}
