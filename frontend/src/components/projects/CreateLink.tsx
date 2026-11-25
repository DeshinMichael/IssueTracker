import { Link } from 'react-router-dom'
import { Plus, ArrowRight } from 'lucide-react'
export function CreateLink({ first = false }: { first?: boolean }) {
  return (
    <Link to="/projects/new" className="primary">
      <Plus size={16} />
      {first ? 'Создать первую доску' : 'Новая доска'}
      {first && <ArrowRight size={16} />}
    </Link>
  )
}
