import { Check, Columns3, Plus } from 'lucide-react'

export function BoardPreview() {
  return (
    <div className="preview-art" aria-hidden="true">
      <div className="halo" />
      <div className="mini-board">
        <div className="mini-head">
          <Columns3 size={14} />
          <i />
        </div>
        <div className="mini-columns">
          {['План', 'В работе', 'Готово'].map((name, i) => (
            <div className="mini-column" key={name}>
              <b>
                <em />
                {name}
              </b>
              {Array.from({ length: i === 0 ? 2 : 1 }, (_, j) => (
                <div className="mini-card" key={j}>
                  <i />
                  <i />
                  <small />
                </div>
              ))}
            </div>
          ))}
        </div>
      </div>
      <div className="float-label add">
        <Plus />
        Добавляйте задачи
      </div>
      <div className="float-label done">
        <Check />
        Отслеживайте прогресс
      </div>
    </div>
  )
}
