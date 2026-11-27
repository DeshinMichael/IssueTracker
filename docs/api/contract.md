# API проектов и доски

Основание: создание проекта по SD16 и чтение доски по SD37.

Базовый путь `/api`, JSON UTF-8, `Content-Type: application/json`. ID - строки UUID, время - UTC ISO 8601. ID создаёт сервер, значения в примерах условные. Пользователь определяется серверной конфигурацией локального режима. Клиент не передаёт `ownerId`, роли, членство или граф.

## POST /api/projects

```json
{"name":"Учебный проект","description":"Работа команды","boardType":"BASIC"}
```

- `name` обязателен. После trim допускается 1-120 Unicode-кодовых точек. Одинаковые названия разрешены.
- `description` необязателен, до 2000 Unicode-кодовых точек. Пробелы по краям удаляются. Отсутствующее, null или пустое значение сохраняется как null.
- `boardType` обязателен, поддерживается только `BASIC`. Неизвестные поля отклоняются.

Одна транзакция создаёт Project, Workflow, три колонки, два перехода, роль «Создатель» с максимальными правами и членство пользователя. Колонки: «Запланировано», «В работе», «Завершено». Первая стартовая, прямые переходы идут от первой ко второй и от второй к третьей. Ошибка откатывает всю операцию. Каждый проект получает собственные объекты и ID.

Ответ `201 Created`, заголовок `Location: /api/projects/{id}/board`. Тело `ProjectSummary`:

```json
{
  "id": "project-uuid",
  "name": "Учебный проект",
  "description": "Работа команды",
  "boardType": "BASIC",
  "createdAt": "2026-11-24T10:00:00Z",
  "currentUserRole": {"name":"Создатель","hasAllPermissions":true}
}
```

## GET /api/projects

Ответ `200 OK`: объект с массивом `items` из ProjectSummary. Пустой список: `{"items":[]}`. Возвращаются проекты пользователя по членству, сортировка `createdAt DESC`, затем `id DESC`. Пагинации нет.

## GET /api/projects/{id}/board

`id` - UUID проекта. Ответ `200 OK`:

```json
{
  "project": {
    "id": "project-uuid",
    "name": "Учебный проект",
    "description": null,
    "boardType": "BASIC",
    "createdAt": "2026-11-24T10:00:00Z",
    "currentUserRole": {"name":"Создатель","hasAllPermissions":true}
  },
  "workflow": {
    "id": "workflow-uuid",
    "startColumnId": "column-1-uuid",
    "columns": [
      {"id":"column-1-uuid","name":"Запланировано","position":0},
      {"id":"column-2-uuid","name":"В работе","position":1},
      {"id":"column-3-uuid","name":"Завершено","position":2}
    ],
    "transitions": [
      {"id":"transition-1-uuid","sourceId":"column-1-uuid","targetId":"column-2-uuid","kind":"FORWARD"},
      {"id":"transition-2-uuid","sourceId":"column-2-uuid","targetId":"column-3-uuid","kind":"FORWARD"}
    ]
  },
  "tasks": []
}
```

`project` имеет формат ProjectSummary. Колонки упорядочены по `position`. Карточки задач и редактор графа пока не реализованы, `tasks` пуст.

## Ошибки

```json
{
  "code": "VALIDATION_ERROR",
  "message": "Проверьте поля формы",
  "fieldErrors": [{"field":"name","code":"REQUIRED","message":"Укажите название проекта, чтобы продолжить."}]
}
```

| HTTP | code | Причина |
|---|---|---|
| 400 | VALIDATION_ERROR | Ошибка значений полей. Коды полей: REQUIRED, TOO_LONG, UNSUPPORTED_VALUE |
| 400 | INVALID_REQUEST | Некорректный JSON, тип, UUID или неизвестное поле, включая ownerId |
| 404 | PROJECT_NOT_FOUND | Проект отсутствует или недоступен пользователю |
| 500 | INTERNAL_ERROR | Ошибка сервера без SQL и стека в ответе |

Если ошибка не относится к конкретному полю, `fieldErrors` равен `[]`.
