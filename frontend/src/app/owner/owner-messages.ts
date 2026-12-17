import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { OwnerConversationsService } from '../api';
import { MessageDraft, MessagingGateway } from '../shared/messaging/messaging-gateway';
import { MessagesView } from '../shared/messaging/messages-view';
import { OwnerContext } from './owner-context';

/** F-CLI-52 : la messagerie de l'établissement choisi, pour son propriétaire et ses gestionnaires (matrice 2.1). */
@Component({
  selector: 'pm-owner-messages',
  imports: [MessagesView],
  template: `
    @if (parkingId(); as scope) {
      <pm-messages-view [gateway]="gateway" basePath="/espace/messages" [scope]="scope" />
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class OwnerMessages {
  private readonly api = inject(OwnerConversationsService);
  private readonly context = inject(OwnerContext);

  protected readonly parkingId = computed(() => this.context.selectedId());

  private parking(): string {
    return this.context.selectedId() ?? '';
  }

  protected readonly gateway: MessagingGateway = {
    list: () => this.api.listParkingConversations(this.parking()),
    get: (id) => this.api.getParkingConversation(this.parking(), id),
    send: (id, draft: MessageDraft) =>
      this.api.sendParkingMessage(
        this.parking(),
        id,
        draft.text || undefined,
        draft.listingId,
        draft.reservationId,
        draft.file ?? undefined,
      ),
    attachment: (id, messageId) =>
      this.api.downloadParkingMessageAttachment(this.parking(), id, messageId),
  };
}
