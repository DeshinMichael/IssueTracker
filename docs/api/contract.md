# API проектов, аутентификации и доски

## 1. Общие соглашения

- Базовый путь: `/api`.
- Формат данных: JSON, UTF-8.
- `Content-Type: application/json`.
- ID - строки UUID.
- Время - UTC ISO 8601.
- ID создаёт сервер, значения в примерах условные.

### 1.1. Аутентификация и безопасность

**Аутентификация.** Выполняется через серверную сессию (HttpOnly cookie, например `SESSION_ID`, `SameSite=Lax`, `Path=/`). При отсутствии или истечении сессии защищённые эндпоинты возвращают `401 UNAUTHORIZED`.

**Защита от CSRF.** Для всех мутирующих запросов (`POST`, `PUT`, `DELETE`, `PATCH`) клиент обязан передавать заголовок `X-CSRF-Token`.

Токен получают через `GET /api/auth/csrf` до регистрации или входа. После успешной регистрации, входа и выхода сервер отзывает старый токен, клиент удаляет его и получает новый. При отсутствии или неверном токене сервер возвращает `403 CSRF_INVALID` без выполнения операции. Отсутствие сессии на защищённом endpoint имеет приоритет и возвращает `401 UNAUTHORIZED`.

**Права операций.** Сервер проверяет матрицу разрешений текущей роли пользователя перед выполнением любого действия. При нехватке прав возвращается `403 FORBIDDEN`. Клиент не передаёт `ownerId`, `creatorId`, роли или граф.

Проект отсутствует или пользователь не состоит в нём - `404 PROJECT_NOT_FOUND`. Для участника проверяются разрешения роли из [Analysis Model](../models/IssueTracker_AnalysisModel.vpp):

| Операция | Проверка |
| --- | --- |
| Создание проекта | Действующая сессия |
| Просмотр доски | `VIEW_BOARD` |
| Создание задачи | `CREATE_TASK` и разрешение создания в стартовой колонке |
| Просмотр задачи | `VIEW_TASK` для задачи в текущей колонке |
| Перенос задачи | `MOVE_TASK` и ограничения роли на выбранный переход |

Роль с `hasAllPermissions: true` разрешает эти действия, но не отменяет проверку принадлежности ресурсов проекту, состояния задачи и существования перехода. Задача вне указанного проекта возвращает `404 TASK_NOT_FOUND`.

### 1.2. Значения по умолчанию и обработка null

Если необязательное поле отсутствует в запросе или явно передано как `null`, сервер применяет значение по умолчанию.

| Тип поля | Значение по умолчанию |
| --- | --- |
| Строки и даты | `null` |
| Массивы | `[]` |
| Приоритет (`priority`) | `"NORMAL"` |

## 2. Аутентификация

### GET /api/auth/csrf

Доступен без входа. Возвращает токен, связанный с текущей сессией, при необходимости создаёт анонимную сессию через `Set-Cookie`. Получение токена не выполняет вход.

**Ответ:** `200 OK`, `Cache-Control: no-store`.

```json
{"token": "csrf-token"}
```

Клиент сохраняет cookie сессии и передаёт значение `token` в `X-CSRF-Token`. Ответы регистрации, входа и выхода не содержат нового CSRF-токена.

### 2.1. POST /api/auth/register

Регистрация нового пользователя и автоматический старт сессии.

**Тело запроса:**

```json
{
  "email": "user@example.com",
  "name": "Иван Иванов",
  "password": "StrongPassword123"
}
```

**Правила валидации:**

- `email` обязателен. Пробелы по краям удаляются, приводится к нижнему регистру. Валидный формат email, до 254 символов. Уникальный.
- `name` обязателен. После trim допускается 1-120 Unicode-кодовых точек.
- `password` обязателен. От 8 до 128 символов, без trim.

**Ответ:** `201 Created`.

**Заголовок:** `Set-Cookie` с сессией.

**Тело ответа (`UserSummary`):**

```json
{
  "id": "user-uuid",
  "email": "user@example.com",
  "name": "Иван Иванов",
  "createdAt": "2026-11-24T09:50:00Z"
}
```

### 2.2. POST /api/auth/login

Вход в систему по учётным данным.

**Тело запроса:**

```json
{
  "email": "user@example.com",
  "password": "StrongPassword123"
}
```

**Ответ:** `200 OK`, заголовок `Set-Cookie` с новой сессией. Тело `UserSummary`.

`email` и `password` обязательны. Email нормализуется и проверяется как при регистрации, пароль передаётся без trim.

### 2.3. GET /api/auth/me

Получение данных текущего пользователя (используется при обновлении страницы на фронтенде).

**Ответ:** `200 OK`, тело `UserSummary`. При отсутствии сессии - `401 UNAUTHORIZED`.

### 2.4. POST /api/auth/logout

Завершение сессии.

**Ответ:** `204 No Content`, заголовок `Set-Cookie` с `Max-Age=0`.

## 3. Проекты и доска

### 3.1. POST /api/projects

**Тело запроса:**

```json
{
  "name": "Учебный проект",
  "description": "Работа команды"
}
```

**Правила валидации и бизнес-логика:**

- `name` обязателен. После trim допускается 1-120 Unicode-кодовых точек, одинаковые названия разрешены.
- `description` необязателен. После trim допускается до 2000 Unicode-кодовых точек, пустая строка сохраняется как `null`.
- Одна транзакция создаёт `Project`, `Workflow`, три колонки, два перехода и членство текущего пользователя с назначением ему встроенной системной роли «Создатель».

**Ответ:** `201 Created`.

**Заголовок:** `Location: /api/projects/{id}/board`.

**Тело ответа (`ProjectSummary`):**

```json
{
  "id": "project-uuid",
  "name": "Учебный проект",
  "description": "Работа команды",
  "createdAt": "2026-11-24T10:00:00Z",
  "currentUserRole": {
    "name": "Создатель",
    "hasAllPermissions": true
  }
}
```

### 3.2. GET /api/projects

Возвращаются только проекты пользователя. Сортировка: `createdAt DESC`, затем `id DESC`.

**Ответ:** `200 OK`. Массив `ProjectSummary` в поле `items`:

```json
{"items": []}
```

### 3.3. GET /api/projects/{id}/board

**Ответ:** `200 OK`. Карточки `tasks` содержат `id`, `title`, `columnId`, `position`, `priority`, `assignees`, `tags`, `dueDate` и `createdAt`. Полный `TaskDetails` возвращает endpoint просмотра задачи.

Колонки упорядочены по `position ASC`, задачи внутри колонки - по `position ASC`, затем `createdAt ASC` и `id ASC`. Пустые `tasks`, `assignees` и `tags` возвращаются как `[]`, отсутствующий срок - `null`.

```json
{
  "project": {
    "id": "project-uuid",
    "name": "Учебный проект",
    "description": null,
    "createdAt": "2026-11-24T10:00:00Z",
    "currentUserRole": {
      "name": "Создатель",
      "hasAllPermissions": true
    }
  },
  "workflow": {
    "id": "workflow-uuid",
    "startColumnId": "column-1-uuid",
    "columns": [
      { "id": "column-1-uuid", "name": "Запланировано", "position": 0 },
      { "id": "column-2-uuid", "name": "В работе", "position": 1 },
      { "id": "column-3-uuid", "name": "Завершено", "position": 2 }
    ],
    "transitions": [
      { "id": "transition-1-uuid", "sourceId": "column-1-uuid", "targetId": "column-2-uuid", "kind": "FORWARD" },
      { "id": "transition-2-uuid", "sourceId": "column-2-uuid", "targetId": "column-3-uuid", "kind": "FORWARD" }
    ]
  },
  "tasks": [
    {
      "id": "task-uuid",
      "title": "Спроектировать схему БД",
      "columnId": "column-1-uuid",
      "position": 0,
      "priority": "HIGH",
      "assignees": [
        { "id": "user-uuid", "name": "Иван Иванов" }
      ],
      "tags": ["backend", "database"],
      "dueDate": "2026-12-01T18:00:00Z",
      "createdAt": "2026-11-24T10:05:00Z"
    }
  ]
}
```

## 4. Задачи

### 4.1. POST /api/projects/{projectId}/tasks

Задача автоматически помещается в стартовую колонку в конец списка.

**Тело запроса:**

```json
{
  "title": "Спроектировать схему БД",
  "description": "Описать таблицы пользователей, проектов и задач",
  "priority": "HIGH",
  "assigneeIds": ["user-uuid"],
  "tags": ["backend", "database"],
  "dueDate": "2026-12-01T18:00:00Z"
}
```

**Правила валидации:**

- `title` обязателен. После trim допускается 1-200 Unicode-кодовых точек.
- `description` необязателен. После trim допускается до 5000 Unicode-кодовых точек, пустая строка сохраняется как `null`.
- `priority` необязателен: `LOW`, `NORMAL`, `HIGH` или `CRITICAL`. По умолчанию `NORMAL`.
- `assigneeIds`: массив UUID. Сервер проверяет, что все переданные ID принадлежат участникам данного проекта. Иначе возвращается `422 ASSIGNEE_NOT_IN_PROJECT`.
- `tags` необязателен. Не более 10 строк, каждая после trim содержит 1-30 Unicode-кодовых точек. Повторяющиеся значения тегов и ID исполнителей отклоняются с `400 VALIDATION_ERROR`, код поля `DUPLICATE`.
- `dueDate` необязателен. UTC ISO 8601 с датой и временем, год от 0001 до 9999 включительно, например `2026-12-01T18:00:00Z`. Прошедшая дата допускается, доли секунды усекаются до микросекунд. Дата вне диапазона возвращает `400 VALIDATION_ERROR` с полем `dueDate` и кодом `INVALID_FORMAT`.
- Элементы массивов не могут быть `null`. Неверные типы и UUID возвращают `400 INVALID_REQUEST`. Остальные нарушения правил полей возвращают `400 VALIDATION_ERROR` с указанием поля.

**Ответ:** `201 Created`.

**Заголовок:** `Location: /api/projects/{projectId}/tasks/{id}`.

**Тело ответа (`TaskDetails`):**

```json
{
  "id": "task-uuid",
  "projectId": "project-uuid",
  "columnId": "column-1-uuid",
  "title": "Спроектировать схему БД",
  "description": "Описать таблицы пользователей, проектов и задач",
  "priority": "HIGH",
  "assignees": [
    { "id": "user-uuid", "name": "Иван Иванов" }
  ],
  "tags": ["backend", "database"],
  "dueDate": "2026-12-01T18:00:00Z",
  "position": 0,
  "creator": { "id": "user-uuid", "name": "Иван Иванов" },
  "createdAt": "2026-11-24T10:05:00Z",
  "updatedAt": "2026-11-24T10:05:00Z"
}
```

### 4.2. GET /api/projects/{projectId}/tasks/{taskId}

**Ответ:** `200 OK`, тело `TaskDetails`.

### 4.3. POST /api/projects/{projectId}/tasks/{taskId}/move

Перенос задачи с проверкой состояния.

**Тело запроса:**

```json
{
  "expectedColumnId": "column-1-uuid",
  "targetColumnId": "column-2-uuid"
}
```

**Правила переноса:**

- `expectedColumnId` и `targetColumnId` обязательны и имеют формат UUID. Обе колонки принадлежат workflow указанного проекта, иначе возвращается `404 COLUMN_NOT_FOUND`.
- Если текущая колонка задачи не совпадает с `expectedColumnId`, возвращается `409 CONFLICT_STATE`.
- Между исходной и целевой колонками должен существовать переход в `workflow.transitions`, иначе возвращается `422 TRANSITION_NOT_ALLOWED`. Ограничения перехода для роли проверяются отдельно, отказ возвращает `403 FORBIDDEN`.
- Задача помещается в конец целевой колонки, `position` назначает сервер, `updatedAt` обновляется.
- Проверка ожидаемого состояния и сохранение выполняются атомарно. Одновременные переносы одной задачи с одной исходной колонкой не могут оба завершиться успешно. При отказе или конфликте данные задачи не меняются.

**Ответ:** `200 OK`, тело `TaskDetails`.

## 5. Ошибки

### 5.1. Формат ответа

Если ошибка не относится к конкретному полю, `fieldErrors` равен `[]`.

```json
{
  "code": "VALIDATION_ERROR",
  "message": "Проверьте поля формы",
  "fieldErrors": [
    {
      "field": "name",
      "code": "REQUIRED",
      "message": "Укажите название проекта"
    }
  ]
}
```

### 5.2. Коды ошибок

| HTTP | code | Причина |
| --- | --- | --- |
| 400 | `VALIDATION_ERROR` | Ошибка значений полей (`REQUIRED`, `TOO_LONG`, `TOO_SHORT`, `INVALID_FORMAT`, `UNSUPPORTED_VALUE`, `DUPLICATE`). |
| 400 | `INVALID_REQUEST` | Некорректный JSON, тип, UUID или неизвестное поле. |
| 401 | `UNAUTHORIZED` | Пользователь не аутентифицирован или сессия истекла. |
| 401 | `INVALID_CREDENTIALS` | Неверный email или пароль при входе. |
| 403 | `CSRF_INVALID` | CSRF-токен отсутствует или неверен. |
| 403 | `FORBIDDEN` | Недостаточно прав роли на действие или выбранный переход. |
| 404 | `PROJECT_NOT_FOUND` | Проект отсутствует или пользователь не состоит в нём. |
| 404 | `TASK_NOT_FOUND` | Задача не найдена в указанном проекте. |
| 404 | `COLUMN_NOT_FOUND` | Исходная или целевая колонка не найдена в workflow проекта. |
| 409 | `EMAIL_ALREADY_EXISTS` | Email уже занят. |
| 409 | `CONFLICT_STATE` | Текущее состояние ресурса не совпадает с ожидаемым (например, задача уже в другой колонке). |
| 422 | `TRANSITION_NOT_ALLOWED` | Переход из текущей колонки в `targetColumnId` запрещён правилами. |
| 422 | `ASSIGNEE_NOT_IN_PROJECT` | Указанный исполнитель не является участником проекта. |
| 500 | `INTERNAL_ERROR` | Ошибка сервера. |
