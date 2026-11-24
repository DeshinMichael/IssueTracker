import { Check } from 'lucide-react'
import { Layout } from '../../components/layout/Layout'
import { ProjectForm } from '../../components/projects/form/ProjectForm'
export function CreateProjectPage() {
  return (
    <Layout page="Новый проект">
      <div className="page-heading">
        <h1>Создание доски задач</h1>
        <p className="subtitle">
          Новое независимое пространство для команды, задач и собственного
          процесса.
        </p>
      </div>
      <div className="form-layout">
        <ProjectForm />

        <aside>
          <div className="panel after">
            <h2>После создания</h2>
            <ol>
              {[
                ['Создаётся отдельный проект', 'Собственная доска и настройки'],
                [
                  'Вы получаете полные права',
                  'Системная роль «Создатель проекта»',
                ],
                ['Откроется новая доска', 'Три колонки для просмотра задач'],
              ].map(([title, detail], i) => (
                <li key={title}>
                  <span>0{i + 1}</span>
                  <div>
                    <b>{title}</b>
                    <small>{detail}</small>
                  </div>
                </li>
              ))}
            </ol>
          </div>
          <div className="private-note">
            <Check size={16} />
            Приватное рабочее пространство
          </div>
        </aside>
      </div>
    </Layout>
  )
}
