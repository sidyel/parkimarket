import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { MeConversationsService } from '../../api';
import { MessageDraft, MessagingGateway } from '../../shared/messaging/messaging-gateway';
import { MessagesView } from '../../shared/messaging/messages-view';

/** F-CLI-52 : la messagerie du client avec les établissements. */
@Component({
  selector: 'pm-client-messages',
  imports: [MessagesView],
  template: '<pm-messages-view [gateway]="gateway" basePath="/mes-messages" />',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ClientMessages {
  private readonly api = inject(MeConversationsService);

  protected readonly gateway: MessagingGateway = {
    list: () => this.api.listMyConversations(),
    get: (id) => this.api.getMyConversation(id),
    send: (id, draft: MessageDraft) =>
      this.api.sendMyMessage(
        id,
        draft.text || undefined,
        draft.listingId,
        draft.reservationId,
        draft.file ?? undefined,
      ),
    attachment: (id, messageId) => this.api.downloadMyMessageAttachment(id, messageId),
  };
}
