# API проектов, аутентификации и доски

## 1. Общие соглашения

- Базовый путь: `/api`.
- Формат данных: JSON, UTF-8.
- `Content-Type: application/json`.
- ID — строки UUID.
- Время — UTC ISO 8601.
- ID создаёт сервер, значения в примерах условные.

### 1.1. Аутентификация и безопасность

**Аутентификация.** Выполняется через серверную сессию (HttpOnly cookie, например `SESSION_ID`, `SameSite=Lax`, `Path=/`). При отсутствии или истечении сессии защищённые эндпоинты возвращают `401 UNAUTHORIZED`.

**Защита от CSRF.** Для всех мутирующих запросов (`POST`, `PUT`, `DELETE`, `PATCH`) клиент обязан передавать заголовок `X-CSRF-Token`.

**Права операций.** Сервер проверяет матрицу разрешений текущей роли пользователя перед выполнением любого действия. При нехватке прав возвращается `403 FORBIDDEN`. Клиент не передаёт `ownerId`, `creatorId`, роли или граф.

### 1.2. Значения по умолчанию и обработка null

Если необязательное поле отсутствует в запросе или явно передано как `null`, сервер применяет значение по умолчанию.

| Тип поля | Значение по умолчанию |
| --- | --- |
| Строки и даты | `null` |
| Массивы | `[]` |
| Приоритет (`priority`) | `"NORMAL"` |

## 2. Аутентификация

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
- `name` обязателен. После trim допускается 1–120 Unicode-кодовых точек.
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

### 2.3. GET /api/auth/me

Получение данных текущего пользователя (используется при обновлении страницы на фронтенде).

**Ответ:** `200 OK`, тело `UserSummary`. При отсутствии сессии — `401 UNAUTHORIZED`.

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

- `name` обязателен. 1–120 Unicode-кодовых точек.
- `description` необязателен. До 2000 Unicode-кодовых точек.
- Одна транзакция создаёт `Project`, `Workflow`, три колонки, два перехода и членство текущего пользователя с назначением ему встроенной системной роли «Создатель» (сущность роли при этом не дублируется в таблице ролей).
- Первая колонка — стартовая, прямые переходы от первой ко второй и от второй к третьей.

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
{"items": [...]}
```

### 3.3. GET /api/projects/{id}/board

**Ответ:** `200 OK`. Карточки `tasks` содержат полные данные.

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

- `assigneeIds`: массив UUID. Сервер проверяет, что все переданные ID принадлежат участникам данного проекта. Иначе возвращается `422 ASSIGNEE_NOT_IN_PROJECT`.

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

- `expectedColumnId` обязателен. Сервер проверяет ожидаемое состояние карточки. Если текущая колонка задачи не совпадает с `expectedColumnId`, возвращается `409 CONFLICT_STATE` (карточка уже перемещена).
- `targetColumnId` обязателен. Переход должен быть разрешён графом `workflow.transitions`.
- При переносе `updatedAt` обновляется.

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
| 400 | `VALIDATION_ERROR` | Ошибка значений полей (`REQUIRED`, `TOO_LONG`, `INVALID_FORMAT`). |
| 400 | `INVALID_REQUEST` | Некорректный JSON, тип, UUID или неизвестное поле. |
| 401 | `UNAUTHORIZED` | Пользователь не аутентифицирован, сессия истекла или отсутствует/неверен CSRF-токен. |
| 401 | `INVALID_CREDENTIALS` | Неверный email или пароль при входе. |
| 403 | `FORBIDDEN` | Недостаточно прав для выполнения действия в проекте (проверка по графу или роли). |
| 404 | `PROJECT_NOT_FOUND` | Проект не найден. |
| 404 | `TASK_NOT_FOUND` | Задача не найдена в указанном проекте. |
| 404 | `COLUMN_NOT_FOUND` | Целевая колонка не найдена. |
| 409 | `EMAIL_ALREADY_EXISTS` | Email уже занят. |
| 409 | `CONFLICT_STATE` | Текущее состояние ресурса не совпадает с ожидаемым (например, задача уже в другой колонке). |
| 422 | `TRANSITION_NOT_ALLOWED` | Переход из текущей колонки в `targetColumnId` запрещён правилами. |
| 422 | `ASSIGNEE_NOT_IN_PROJECT` | Указанный исполнитель не является участником проекта. |
| 500 | `INTERNAL_ERROR` | Ошибка сервера. |
