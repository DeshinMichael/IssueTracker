# Сервер IssueTracker

Совместный запуск с интерфейсом описан в [общей инструкции](../README.md#общий-запуск).

Требуются JDK 21 и Docker с поддержкой Linux-контейнеров. Maven загружается через Wrapper.

## Запуск

Из корня репозитория скопируйте `.env.example` в `.env`. Задайте свой `POSTGRES_PASSWORD`. Файл `.env` исключён из Git.

```powershell
Copy-Item .env.example .env
docker compose up -d --wait
cd backend
.\mvnw.cmd spring-boot:run
```

На Linux и macOS используйте `cp` и `./mvnw`. Запускайте сервер из `backend`. Spring Boot подключается к базе через `../compose.yaml` и при необходимости запускает её. Файл `.env` читает только Compose. Кавычки, экранирование и подстановка переменных обрабатываются по его правилам.

Сервер слушает `127.0.0.1:8080`, PostgreSQL - `127.0.0.1:55432`. Порт базы можно изменить через `POSTGRES_PORT`. Чтобы остановить сервер, нажмите Ctrl+C. Команда `docker compose stop` из корня останавливает базу с сохранением данных.

Для первого сценария запустите сервер с профилем `local`:

```powershell
.\mvnw.cmd spring-boot:run '-Dspring-boot.run.profiles=local'
```

UUID пользователя указан в `application-local.properties`. Его можно заменить переменной окружения `ISSUETRACKER_LOCAL_USER_ID`, заданной в оболочке перед запуском. Пользователь создаётся при запуске, повторный запуск не создаёт дубликат. Код API получает его через `CurrentUser.id()`.

Собранный JAR запускается из `backend` командой `java -jar target/backend-0.1.0-SNAPSHOT.jar --spring.profiles.active=local`. Без профиля или явно заданного `ISSUETRACKER_LOCAL_ENABLED=true` локальный режим выключен. Переменные локального пользователя в `.env` больше не используются.

По умолчанию локальный режим выключен и доступ к API закрыт. Включённый режим допускает только подключения с loopback-адреса. Это режим разработки без полноценного входа, для публичного размещения он не подходит.

## API первого сценария

- `POST /api/projects` создаёт проект с тремя колонками и ролью создателя.
- `GET /api/projects` возвращает проекты текущего пользователя по членству.
- `GET /api/projects/{id}/board` возвращает сохранённую доску. Список задач пока пуст.

Форматы запросов, ответов и ошибок описаны в [контракте API](../docs/api/first-scenario.md). Пример для сервера с профилем `local`:

```powershell
$demoProject = Invoke-RestMethod -Method Post -Uri http://127.0.0.1:8080/api/projects -ContentType application/json -Body '{"name":"Demo","boardType":"BASIC"}'
Invoke-RestMethod -Uri http://127.0.0.1:8080/api/projects
Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/projects/$($demoProject.id)/board"
```

## База данных

Flyway применяет SQL из `src/main/resources/db/migration`. Hibernate работает с `ddl-auto=validate` и не изменяет схему. Данные PostgreSQL хранятся в томе `issuetracker_postgres_data`. Команда `docker compose down` сохраняет том. Параметр `-v` удаляет его вместе с данными.

Первая миграция хранит объекты UC «Создать проект» / SD16 из [контракта API](../docs/api/first-scenario.md): проекты, workflow, колонки, переходы, роли, пользователей и членство. Роль участника привязана к тому же проекту, колонки перехода и начальная колонка - к тому же workflow.

Проект, workflow, колонки, переходы, роль и членство создаются в одной транзакции. Проверка внешнего ключа начальной колонки отложена до её завершения. Названия проектов могут совпадать. Сущности JPA используют существующую схему.

## Проверка

Из `backend` при работающем Docker:

```powershell
.\mvnw.cmd verify
```

Тесты используют временные PostgreSQL через Testcontainers и отдельные Compose-проекты. Локальная база не меняется. Проверяются миграция, настройки подключения, создание и чтение проектов, откат транзакции, валидация и доступ к API в обоих режимах.
