import { InvitationsPage } from '../../pages/invitations/InvitationsPage'
import { InvitationPreviewPage } from '../../pages/invitations/InvitationPreviewPage'
import {
  invitationPreviewLoader,
  invitationsLoader,
  replyInvitationAction,
} from '../../pages/invitations/invitationsRoute'
import { ProjectPeoplePage } from '../../pages/project-people/ProjectPeoplePage'
import {
  projectPeopleAction,
  projectPeopleLoader,
} from '../../pages/project-people/projectPeopleRoute'
import '../../styles/people.css'
import { invitationsPath } from '../paths'
import type { Feature } from '../features'
export default {
  invitationLink: true,
  publicRoutes: [
    {
      path: invitationsPath + '/:token',
      element: <InvitationPreviewPage />,
      loader: invitationPreviewLoader,
      action: replyInvitationAction,
    },
  ],
  routes: [
    {
      path: invitationsPath,
      element: <InvitationsPage />,
      loader: invitationsLoader,
      action: replyInvitationAction,
    },
  ],
  members: {
    Page: ProjectPeoplePage,
    loader: projectPeopleLoader,
    action: projectPeopleAction,
  },
} satisfies Feature
