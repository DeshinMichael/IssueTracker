import { EditableTaskDetailsPage } from '../../pages/task-details/EditableTaskDetailsPage'
import { taskDetailsLoader } from '../../pages/task-details/editableTaskDetailsLoader'
import { taskDetailsAction } from '../../pages/task-details/taskDetailsAction'
import '../../styles/task-edit.css'
import { taskDeadlineClass } from '../taskDeadline'
import type { Feature } from '../features'
export default {
  taskDetails: {
    Page: EditableTaskDetailsPage,
    loader: taskDetailsLoader,
    action: taskDetailsAction,
  },
  deadlineClass: taskDeadlineClass,
} satisfies Feature
