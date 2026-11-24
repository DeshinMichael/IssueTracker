import { useParams } from 'react-router-dom'
import { BoardContent } from '../../components/board/BoardContent'

export function BoardPage() {
  const { id } = useParams()
  return <BoardContent key={id} projectId={id!} />
}
