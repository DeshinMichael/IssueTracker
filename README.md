# IssueTracker

Учебный трекер задач.

## Запуск

Нужны JDK 21, Node.js 22.12+ или 24 LTS и Docker с Linux-контейнерами.

Команды для PowerShell из корня репозитория. При первом запуске скопируйте `.env.example` в `.env` и задайте свой `POSTGRES_PASSWORD`.

В первом терминале:

```powershell
docker compose up -d --wait
cd backend
.\mvnw.cmd spring-boot:run
```

Во втором терминале:

```powershell
cd frontend
npm.cmd ci
npm.cmd run dev -- --host 127.0.0.1 --port 5173 --strictPort
```

Откройте [приложение](http://127.0.0.1:5173/projects). Сервер: `127.0.0.1:8080`, БД: `127.0.0.1:55432`.

На Linux и macOS используйте `./mvnw` и `npm`.

## Настройки

Настройки БД: [.env.example](.env.example). Адрес API для Vite: `API_PROXY_TARGET` в `frontend/.env.local`, образец - [frontend/.env.example](frontend/.env.example).

По умолчанию API использует регистрацию, серверные сессии и CSRF по [контракту](docs/api/contract.md). После перезапуска сервера нужен повторный вход. Прежние локальные пользователи не получают учётные данные автоматически.

Профиль `local` включает тестового пользователя для API проектов, доступного с loopback-адреса: `.\mvnw.cmd spring-boot:run '-Dspring-boot.run.profiles=local'`. API авторизации всегда работает через настоящую сессию.

Фронтенд пока не адаптирован к авторизации и изменению API проектов, это задача [#18](https://github.com/DeshinMichael/IssueTracker/issues/18).

## Остановка и проверки

Остановка БД: `docker compose stop` из корня. `docker compose down -v` удаляет данные.

Из `backend`: `./mvnw verify` или `.\mvnw.cmd verify`.

Из `frontend`: `npm.cmd run build` и `npm.cmd run format:check`.

[Vision](docs/vision.pdf) · [Analysis Model](docs/models/IssueTracker_AnalysisModel.vpp) · [Контракт API](docs/api/contract.md).
