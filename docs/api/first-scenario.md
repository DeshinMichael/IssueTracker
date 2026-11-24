# Контракт API первого сценария 
- **Макеты (Figma):** [IssueTracker — Desktop Design System & UX Scenarios](https://www.figma.com/design/kwvaCWP0qG8CErf7A9bKlZ/IssueTracker-%E2%80%94-Desktop-Design-System---UX-Scenarios?node-id=23-1378)

---

## 1. Общие правила контракта

- **Базовый путь:** `/api`
- **Формат данных:** JSON в кодировке UTF-8 (`Content-Type: application/json; charset=utf-8`).
- **Идентификаторы (`id`):** строки в формате UUID, генерируются на стороне сервера.
- **Дата и время:** строки в формате UTC ISO 8601 (например, `2026-11-24T10:00:00Z`).
- **Ограничения запроса:** клиент **не передаёт** `ownerId`, роль пользователя, членство в проекте или граф жизненного цикла. Эти сущности автоматически формируются и привязываются на сервере к локальному тестовому пользователю.

---

## 2. Эндпоинты первого сценария

### 2.1. Создание проекта — `POST /api/projects`

Создаёт новый проект, связывает его с локальным тестовым пользователем, назначает ему роль «Создатель» с максимальными правами и создаёт стартовый граф жизненного цикла для типа доски `BASIC`.

**Запрос (`application/json`):**
```json
{
  "name": "Учебный проект",
  "description": "Работа команды",
  "boardType": "BASIC"
}
```

**Правила валидации и нормализации полей:**
- `name` *(обязательное, string)*: после удаления пробелов по краям (`trim`) длина должна составлять от `1` до `120` Unicode-кодовых точек. Одинаковые названия у разных проектов разрешены.
- `description` *(необязательное, string | null)*: до `2000` Unicode-кодовых точек. Если поле отсутствует, передано как `null` или после удаления пробелов по краям является пустой строкой, на сервере сохраняется как `null`.
- `boardType` *(обязательное, string)*: поддерживается только значение `"BASIC"`.
- Любые неизвестные поля в теле запроса (включая `ownerId`) запрещены и приводят к ошибке `400 INVALID_REQUEST`.

**Ответ `201 Created`:**
- **Заголовок:** `Location: /api/projects/{id}/board`
- **Тело ответа (`ProjectSummary`):**
```json
{
  "id": "uuid",
  "name": "Учебный проект",
  "description": "Работа команды",
  "boardType": "BASIC",
  "createdAt": "2026-11-24T10:00:00Z",
  "currentUserRole": {
    "name": "Создатель",
    "hasAllPermissions": true
  }
}
```
> Обозначение `"uuid"` в примере условное — сервер возвращает корректный сгенерированный UUID.

---

### 2.2. Получение списка проектов — `GET /api/projects`

Возвращает проекты локального тестового пользователя по членству без пагинации.

**Ответ `200 OK`:**
- `items` — массив объектов `ProjectSummary` (формат совпадает с телом ответа `POST /api/projects`).
- При отсутствии проектов возвращается `{"items":[]}`.
- **Порядок сортировки:** `createdAt DESC`, затем `id DESC`.

```json
{
  "items": [
    {
      "id": "uuid",
      "name": "Учебный проект",
      "description": "Работа команды",
      "boardType": "BASIC",
      "createdAt": "2026-11-24T10:00:00Z",
      "currentUserRole": {
        "name": "Создатель",
        "hasAllPermissions": true
      }
    }
  ]
}
```

---

### 2.3. Открытие доски проекта — `GET /api/projects/{id}/board`

Возвращает данные выбранного проекта, его собственный граф жизненного цикла (колонки и допустимые переходы) и список задач на доске.

**Параметры пути:**
- `id` — UUID проекта.

**Ответ `200 OK`:**
```json
{
  "project": {
    "id": "project-uuid",
    "name": "Учебный проект",
    "description": null,
    "boardType": "BASIC",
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
  "tasks": []
}
```
> Идентификаторы `project-uuid`, `workflow-uuid`, `column-*-uuid`, `transition-*-uuid` в примере условные: в реальном API все они являются серверными UUID. Объекты графа у каждого проекта собственные, колонки упорядочиваются по `position`.

---

## 3. Формат ошибок

Все ошибки возвращаются в едином JSON-формате. Если ошибка не относится к конкретному полю запроса, поле `fieldErrors` передаётся как пустой массив `[]`.

**Пример ответа с ошибкой валидации (`400 Bad Request`):**
```json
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
```

**Коды ошибок:**

| HTTP-статус | Код (`code`) | Описание | `fieldErrors` |
|---|---|---|---|
| `400 Bad Request` | `VALIDATION_ERROR` | Ошибка валидации значений полей. Коды ошибок полей: `REQUIRED` (не заполнено обязательное поле), `TOO_LONG` (превышена максимальная длина), `UNSUPPORTED_VALUE` (неподдерживаемое значение, например `boardType` не равен `"BASIC"`). | Массив ошибок по полям |
| `400 Bad Request` | `INVALID_REQUEST` | Некорректный JSON, невалидный UUID, неверный тип данных или наличие неизвестного поля в запросе (включая `ownerId`). | `[]` |
| `404 Not Found` | `PROJECT_NOT_FOUND` | Проект с указанным `id` отсутствует или недоступен локальному тестовому пользователю. | `[]` |
| `500 Internal Server Error` | `INTERNAL_ERROR` | Внутренняя ошибка сервера (общее сообщение без SQL-запросов и стектрейса). | `[]` |

