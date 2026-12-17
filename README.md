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

Локальные письма остаются в [Mailpit](http://127.0.0.1:8025). Для другого SMTP-сервера задайте `SPRING_MAIL_HOST`, `SPRING_MAIL_PORT` и `MAIL_FROM` в окружении бэкенда. Адрес приложения в ссылках задаёт `FRONTEND_URL` (по умолчанию `http://127.0.0.1:5173`).

На Linux и macOS используйте `./mvnw` и `npm`.

## Настройки

Настройки БД: [.env.example](.env.example). Адрес API для Vite: `API_PROXY_TARGET` в `frontend/.env.local`, образец - [frontend/.env.example](frontend/.env.example).

Для проверки интерфейса запустите сервер с обычным профилем, откройте приложение и создайте аккаунт. После перезапуска сервера войдите снова. Сессии и CSRF описаны в [контракте API](docs/api/contract.md).

Для изолированной проверки API проектов с loopback-адреса можно запустить профиль `local`: `.\mvnw.cmd spring-boot:run '-Dspring-boot.run.profiles=local'`. Этот профиль подставляет тестового пользователя для проектов. API авторизации в нём по-прежнему использует сессии.

## Остановка и проверки

Команда `docker compose stop` из корня останавливает БД и Mailpit. `docker compose down -v` удаляет данные.

Из `backend`: `./mvnw verify` или `.\mvnw.cmd verify`.

Из `frontend`: `npm.cmd run build` и `npm.cmd run format:check`.

[Vision](docs/vision.pdf) · [Analysis Model](docs/models/IssueTracker_AnalysisModel.vpp) · [Контракт API](docs/api/contract.md).
