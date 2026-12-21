import { replace, type ActionFunctionArgs } from 'react-router-dom'
import { changeTaskComment, updateTaskDetails } from '../../api/taskDetails'
import { ApiError } from '../../api/request'
import { isTaskPriority, type CreateTask } from '../../api/tasks'
import { loginPathFor } from '../../app/paths'

export async function taskDetailsAction({
  params,
  request,
}: ActionFunctionArgs): Promise<Response | { error?: string; success?: true }> {
  const { id, taskId } = params
  if (!id || !taskId) throw new Response(null, { status: 404 })
  const form = await request.formData()
  const intent = form.get('intent')
  const { signal } = request
  const success = { success: true as const }

  try {
    if (intent === 'edit' || intent === 'tags') {
      const expectedUpdatedAt = String(form.get('expectedUpdatedAt') ?? '')
      if (!expectedUpdatedAt)
        return { error: 'Обновите данные задачи перед сохранением.' }
      if (intent === 'tags') {
        const tags = form.getAll('tags').map((item) => String(item).trim())
        if (
          tags.length > 10 ||
          tags.some((tag) => !tag || [...tag].length > 30) ||
          new Set(tags).size !== tags.length
        )
          return { error: 'Укажите до 10 разных тегов, каждый до 30 символов.' }
        await updateTaskDetails(id, taskId, { tags, expectedUpdatedAt }, signal)
        return success
      }

      const patch: Partial<CreateTask> = {}
      if (form.has('title')) {
        const title = String(form.get('title')).trim()
        if (!title || [...title].length > 200)
          return { error: 'Название должно содержать от 1 до 200 символов.' }
        patch.title = title
      }
      if (form.has('description')) {
        const description = String(form.get('description')).trim()
        if ([...description].length > 5000)
          return { error: 'Описание должно содержать до 5000 символов.' }
        patch.description = description || null
      }
      if (form.has('priority')) {
        const priority = form.get('priority')
        if (!isTaskPriority(priority)) return { error: 'Выберите приоритет.' }
        patch.priority = priority
      }
      if (form.has('dueDate')) {
        const input = String(form.get('dueDate'))
        const due = input ? new Date(input) : null
        if (
          due &&
          (!Number.isFinite(due.getTime()) ||
            due.getUTCFullYear() < 1 ||
            due.getUTCFullYear() > 9999)
        )
          return { error: 'Укажите корректные дату и время.' }
        due?.setUTCSeconds(0, 0)
        patch.dueDate = due?.toISOString() ?? null
      }
      if (form.has('assigneesChanged'))
        patch.assigneeIds = form.getAll('assigneeIds').map(String)
      if (Object.keys(patch).length > 0)
        await updateTaskDetails(
          id,
          taskId,
          { ...patch, expectedUpdatedAt },
          signal,
        )
      return success
    }

    if (
      intent === 'add-comment' ||
      intent === 'edit-comment' ||
      intent === 'delete-comment'
    ) {
      const commentId =
        intent === 'add-comment' ? null : String(form.get('commentId') ?? '')
      const text =
        intent === 'delete-comment'
          ? null
          : String(form.get('text') ?? '').trim()
      if (commentId === '') return { error: 'Комментарий не выбран.' }
      if (text !== null && (!text || [...text].length > 5000))
        return {
          error: 'Текст комментария должен содержать от 1 до 5000 символов.',
        }
      await changeTaskComment(id, taskId, commentId, text, signal)
      return success
    }
    return { error: 'Действие не поддерживается.' }
  } catch (error) {
    if (signal.aborted) throw error
    if (error instanceof ApiError && error.status === 401)
      return replace(loginPathFor(new URL(request.url), true))
    if (error instanceof ApiError && error.status === 409)
      return {
        error:
          'Задача изменилась. Сверьте черновик с сохранёнными данными перед повтором.',
      }
    return {
      error:
        error instanceof Error
          ? error.message
          : 'Не удалось сохранить изменение.',
    }
  }
}
