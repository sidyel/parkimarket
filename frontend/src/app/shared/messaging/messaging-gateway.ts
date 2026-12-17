import { Observable } from 'rxjs';
import { ConversationList, ConversationThread } from '../../api';

/** Un message à envoyer : un texte ou une pièce jointe, et l'annonce ou la réservation dont il parle (F-CLI-52). */
export interface MessageDraft {
  readonly text: string;
  readonly file: File | null;
  readonly listingId?: string;
  readonly reservationId?: string;
}

/** Les deux côtés de la messagerie (client, établissement) se présentent de la même façon à l'écran. */
export interface MessagingGateway {
  list(): Observable<ConversationList>;
  get(id: string): Observable<ConversationThread>;
  send(id: string, draft: MessageDraft): Observable<ConversationThread>;
  attachment(id: string, messageId: string): Observable<Blob>;
}
