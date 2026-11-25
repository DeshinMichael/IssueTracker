import { LockKeyhole } from 'lucide-react'
import { BoardPreview } from './BoardPreview'
import { CreateLink } from '../CreateLink'

export function Welcome() {
  return (
    <>
      <h1>Добро пожаловать!</h1>
      <p className="subtitle">
        Здесь будут ваши проекты, задачи и рабочие доски.
      </p>
      <section className="welcome">
        <div className="welcome-copy">
          <span className="eyebrow">● &nbsp;Ваш первый проект</span>
          <h2>
            Создайте свою
            <br />
            <span>первую доску</span>
          </h2>
          <p>
            Организуйте работу команды в одном месте: создайте проект и следите
            за задачами на доске.
          </p>
          <CreateLink first />
          <small>
            <LockKeyhole />
            Вы автоматически получите полный доступ к проекту
          </small>
        </div>
        <BoardPreview />
      </section>
      <div className="section-heading">
        <h2>Как начать работу</h2>
        <small>Три простых шага</small>
      </div>
      <ol className="steps">
        {[
          [
            'Название проекта',
            'Укажите название и, при желании, описание рабочего пространства.',
          ],
          [
            'Тип доски',
            'Для нового проекта используется доска задач с колонками.',
          ],
          ['Начало работы', 'После создания откроется доска вашего проекта.'],
        ].map(([name, text], i) => (
          <li key={name}>
            <span>0{i + 1}</span>
            <div>
              <b>{name}</b>
              <p>{text}</p>
            </div>
          </li>
        ))}
      </ol>
    </>
  )
}
