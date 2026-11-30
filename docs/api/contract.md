# API проектов, аутентификации и доски
Базовый путь `/api`, JSON UTF-8, `Content-Type: application/json`. ID - строки UUID, время - UTC ISO 8601.
Аутентификация выполняется через серверную сессию (`HttpOnly` cookie, например `SESSION_ID`, `SameSite=Lax`, `Path=/`). При отсутствии или истечении сессии защищённые эндпоинты возвращают `401 UNAUTHORIZED`.
# Аутентификация
## POST /api/auth/register
Регистрация нового пользователя и автоматический старт сессии.
**Тело запроса:**


{
  "email": "user@example.com",
  "name": "Иван Иванов",
  "password": "StrongPassword123"
}
**Правила валидации:**
`email` - обязателен, trim + lowercase, до 254 символов, уникальный.
`name` - обязателен, 1–120 символов.
`password` - обязателен, 8–128 символов.
Ответ `201 Created`, заголовок `Set-Cookie` с идентификатором сессии.
**Тело UserSummary:**

{
  "id": "user-uuid",
  "email": "user@example.com",
  "name": "Иван Иванов",
  "createdAt": "2026-11-24T09:50:00Z"
}
## POST /api/auth/login
Вход в систему по учётным данным.
**Тело запроса:**


{
  "email": "user@example.com",
  "password": "StrongPassword123"
}
**Правила валидации:**
`email` - обязателен (trim + lowercase).
`password` - обязателен (без trim).
Ответ `200 OK`, заголовок `Set-Cookie` с новой сессией.
**Тело UserSummary:**

{
  "id": "user-uuid",
  "email": "user@example.com",
  "name": "Иван Иванов",
  "createdAt": "2026-11-24T09:50:00Z"
}
## POST /api/auth/logout
Завершение текущей сессии пользователя. Тело запроса не требуется.
Ответ `204 No Content`, заголовок `Set-Cookie` с очисткой cookie сессии (`Max-Age=0`).
# Проекты и доска
## POST /api/projects
**Тело запроса:**


{
  "name": "Учебный проект",
  "description": "Работа команды"
}
**Правила валидации:**
`name` - обязателен, 1–120 символов.
`description` - необязателен, до 2000 символов.
Одна транзакция создаёт Project, Workflow, три колонки («Запланировано», «В работе», «Завершено»), два перехода и членство пользователя с системной ролью Создателя.
Ответ `201 Created`, заголовок `Location: /api/projects/{id}/board`.
**Тело ProjectSummary:**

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
## GET /api/projects
Ответ `200 OK`: список проектов пользователя в объекте `{"items": [...]}`.
## GET /api/projects/{id}/board
Получение данных доски проекта (проект, workflow, колонки, переходы и задачи со всеми обновленными полями).
**Ответ 200 OK:**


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
Колонки упорядочены по `position`. Задачи отсортированы по `position ASC`, затем `createdAt ASC`.
# Задачи
## POST /api/projects/{projectId}/tasks
Создание новой задачи в проекте. Автоматически помещается в стартовую колонку.
**Тело запроса:**


{
  "title": "Спроектировать схему БД",
  "description": "Описать таблицы пользователей, проектов и задач",
  "priority": "HIGH",
  "assigneeIds": ["user-uuid"],
  "tags": ["backend", "database"],
  "dueDate": "2026-12-01T18:00:00Z"
}
**Правила валидации:**
`title` - обязателен, 1–200 символов.
`description` - необязателен, до 5000 символов.
`priority` - необязателен ("LOW", "NORMAL", "HIGH", "CRITICAL"). По умолчанию: "NORMAL".
`assigneeIds` - необязателен, массив UUID пользователей.
`tags` - необязателен, массив строк (до 10 тегов, каждый до 30 символов).
`dueDate` - необязателен, дата в формате ISO 8601.
Ответ `201 Created`, заголовок `Location: /api/projects/{projectId}/tasks/{id}`.
**Тело TaskDetails:**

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
## GET /api/projects/{projectId}/tasks/{taskId}
Просмотр детальной информации по карточке задачи. Ответ `200 OK`, тело `TaskDetails`.
## POST /api/projects/{projectId}/tasks/{taskId}/move
Перенос задачи в другую колонку согласно правилам переходов (`transitions`) workflow проекта.
**Тело запроса:**


{
  "targetColumnId": "column-2-uuid"
}
**Правила переноса:**
`targetColumnId` - обязателен, UUID колонки текущего проекта.
Переход должен быть разрешён графом `workflow.transitions`.
Задача помещается в конец целевой колонки, `updatedAt` обновляется.
Ответ `200 OK`, тело `TaskDetails`.
# Ошибки
**Формат ответа с ошибкой:**

{
  "code": "VALIDATION_ERROR",
  "message": "Проверьте поля формы",
  "fieldErrors": [
    {
      "field": "name",
      "code": "REQUIRED",
      "message": "Укажите название проекта, чтобы продолжить."
    }
  ]
}
Если ошибка не относится к конкретному полю, `fieldErrors` равен `[]`.
**Список кодов ошибок:**

HTTP
code
Причина
400
VALIDATION_ERROR
Ошибка значений полей (`REQUIRED`, `TOO_LONG`, `TOO_SHORT`, `INVALID_FORMAT`, `UNSUPPORTED_VALUE`).
400
INVALID_REQUEST
Некорректный JSON, тип, UUID или неизвестное поле.
401
UNAUTHORIZED
Пользователь не аутентифицирован или сессия истекла.
401
INVALID_CREDENTIALS
Неверный email или пароль при входе.
403
FORBIDDEN
Недостаточно прав для выполнения действия в проекте.
404
PROJECT_NOT_FOUND
Проект отсутствует или недоступен пользователю.
404
TASK_NOT_FOUND
Задача не найдена в указанном проекте.
404
COLUMN_NOT_FOUND
Целевая колонка не найдена в workflow проекта.
409
EMAIL_ALREADY_EXISTS
Пользователь с таким email уже зарегистрирован.
422
TRANSITION_NOT_ALLOWED
Переход из текущей колонки в targetColumnId запрещён правилами workflow.
500
INTERNAL_ERROR
Ошибка сервера без SQL и стека в ответе.


