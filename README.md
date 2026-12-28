# IssueTracker

Учебный трекер задач с настраиваемыми переходами между колонками и правами участников.

## Запуск

Нужны JDK 21, Node.js 22.12+ или 24 LTS и Docker с Linux-контейнерами и Compose.

Скопируйте [`.env.example`](.env.example) в `.env` и задайте свой `POSTGRES_PASSWORD`. Откройте два терминала PowerShell в корне репозитория.

В первом терминале запустите PostgreSQL, Mailpit и сервер. При первом запуске сервер применит миграции к новой базе.

```powershell
docker compose up -d --wait
cd backend
.\mvnw.cmd spring-boot:run
```

Во втором терминале установите зависимости и запустите клиент.

```powershell
cd frontend
npm.cmd ci
npm.cmd run dev -- --host 127.0.0.1 --port 5173 --strictPort
```

На Linux и macOS замените `.\mvnw.cmd` на `./mvnw`, а `npm.cmd` на `npm`.

Откройте [IssueTracker](http://127.0.0.1:5173/projects) и зарегистрируйтесь. Для проверки приглашений зарегистрируйте второго пользователя в другом профиле браузера.

## Настройки и ограничения

- По умолчанию сервер слушает `127.0.0.1:8080`, PostgreSQL доступен на `127.0.0.1:55432`. Адрес API для клиента задаётся через `API_PROXY_TARGET` в `frontend/.env.local` по [образцу](frontend/.env.example).
- Письма по умолчанию попадают в [Mailpit](http://127.0.0.1:8025). Для внешнего SMTP задайте `SPRING_MAIL_HOST`, `SPRING_MAIL_PORT` и `MAIL_FROM` в окружении сервера. Адрес приложения в ссылках задаёт `FRONTEND_URL` (по умолчанию `http://127.0.0.1:5173`).
- После перезапуска сервера нужно войти заново.
- Доска проверяет изменения через 7 секунд после завершения предыдущего запроса. В скрытой вкладке опрос приостанавливается и возобновляется при её открытии.

Для изолированной проверки API запустите в `backend` команду `.\mvnw.cmd spring-boot:run '-Dspring-boot.run.profiles=local'`. В профиле `local` сервер подставляет тестового пользователя и пропускает проверку CSRF для запросов с `127.0.0.1` или `::1` к `/api/**`, кроме `/api/auth/**`. Для проверки прав разных пользователей запускайте сервер без этого профиля.

## Проверки и остановка

| Каталог | Команды |
| --- | --- |
| `backend` | `.\mvnw.cmd verify` |
| `frontend` | `npm.cmd run build` и `npm.cmd run format:check` |

Остановите клиент и сервер сочетанием `Ctrl+C`. Из корня репозитория выполните `docker compose stop`, чтобы остановить PostgreSQL и Mailpit. **Команда `docker compose down -v` удаляет том с данными проекта.**

## Документация

[Vision](docs/vision.pdf) · [Analysis Model](docs/models/IssueTracker_AnalysisModel.vpp) · [Design Model](docs/models/IssueTracker%20Design%20Model.vpp) · [Контракт API](docs/api/contract.md).
