import { DatePipe } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  effect,
  inject,
  input,
  signal,
  untracked,
} from '@angular/core';
import { TranslatePipe } from '@ngx-translate/core';
import {
  AdminConversationsService,
  AdminRentalDisputesService,
  ConversationThread,
  RentalDisputeFile,
} from '../../api';
import { FcfaPipe } from '../../shared/pipes/fcfa.pipe';

/**
 * F-ADM-40, F-ADM-41 : le dossier d'un litige de location, en lecture : les deux versions, les états des lieux de
 * départ et de retour (avec le désaccord et les photos du client), les frais et la conversation.
 */
@Component({
  selector: 'pm-dispute-file',
  imports: [DatePipe, FcfaPipe, TranslatePipe],
  template: `
    @if (file(); as dossier) {
      <div class="df" data-dispute-file>
        @for (item of dossier.disputes; track item.id) {
          <section class="df__block">
            <h3 class="heading-3">{{ 'disputeFile.versions' | translate }}</h3>
            <p>
              <strong>{{ 'dispute.openedBy.' + item.openedBy | translate }}</strong> :
              {{ item.reason }}
            </p>
            <p>{{ item.description }}</p>
            @if (item.response) {
              <p>
                <strong>{{ 'dispute.otherVersion' | translate }}</strong> : {{ item.response }}
              </p>
            }
            <ul class="df__photos">
              @for (photo of item.clientFiles.concat(item.parkingFiles); track $index) {
                <li>
                  <img
                    [src]="photo.src"
                    [attr.srcset]="photo.srcset"
                    sizes="96px"
                    alt=""
                    loading="lazy"
                  />
                </li>
              }
            </ul>
          </section>
        }
        @for (inspection of dossier.inspections; track inspection.id) {
          <section class="df__block" data-inspection>
            <h3 class="heading-3">{{ 'inspection.title.' + inspection.type | translate }}</h3>
            <p>
              {{
                'disputeFile.figures'
                  | translate: { km: inspection.mileage, fuel: inspection.fuelLevel }
              }}
            </p>
            @if (inspection.damages.length) {
              <p>{{ inspection.damages.join(', ') }}</p>
            }
            @if (inspection.notes) {
              <p>{{ inspection.notes }}</p>
            }
            <ul class="df__photos">
              @for (photo of inspection.photos; track $index) {
                <li>
                  <img
                    [src]="photo.src"
                    [attr.srcset]="photo.srcset"
                    sizes="96px"
                    alt=""
                    loading="lazy"
                  />
                </li>
              }
            </ul>
            @if (inspection.clientComment || inspection.clientPhotos.length) {
              <div class="df__client" data-client-disagreement>
                <strong>{{ 'disputeFile.clientVersion' | translate }}</strong>
                @if (inspection.clientComment) {
                  <p>{{ inspection.clientComment }}</p>
                }
                <ul class="df__photos">
                  @for (photo of inspection.clientPhotos; track $index) {
                    <li>
                      <img
                        [src]="photo.src"
                        [attr.srcset]="photo.srcset"
                        sizes="96px"
                        alt=""
                        loading="lazy"
                      />
                    </li>
                  }
                </ul>
              </div>
            }
          </section>
        }
        @for (fee of dossier.returnFees; track fee.id) {
          <section class="df__block">
            <h3 class="heading-3">{{ 'returnFees.title' | translate }}</h3>
            <p>{{ fee.total | fcfa }}</p>
          </section>
        }
        <section class="df__block" data-conversation>
          <h3 class="heading-3">{{ 'disputeFile.conversation' | translate }}</h3>
          @if (thread()?.messages?.length) {
            <ul class="df__messages">
              @for (message of thread()!.messages; track message.id) {
                <li>
                  <strong>{{ 'disputeFile.side.' + message.side | translate }}</strong>
                  <span class="df__muted">{{
                    message.createdAt | date: 'dd/MM/yyyy HH:mm' : 'Africa/Dakar'
                  }}</span>
                  <p>{{ message.body }}</p>
                </li>
              }
            </ul>
          } @else {
            <p class="df__muted">{{ 'disputeFile.noMessages' | translate }}</p>
          }
        </section>
      </div>
    }
  `,
  styles: `
    .df {
      display: grid;
      gap: var(--space-3);
    }

    .df__block {
      display: grid;
      gap: var(--space-2);
      padding: var(--space-3);
      border-radius: var(--radius-md);
      background: var(--surface-sunken);
    }

    .df h3,
    .df p {
      margin: 0;
    }

    .df__muted {
      color: var(--ink-muted);
    }

    .df__photos,
    .df__messages {
      display: flex;
      flex-wrap: wrap;
      gap: var(--space-2);
      margin: 0;
      padding: 0;
      list-style: none;
    }

    .df__messages {
      flex-direction: column;
    }

    .df__photos img {
      width: 96px;
      height: 96px;
      border-radius: var(--radius-md);
      object-fit: cover;
    }

    .df__client {
      display: grid;
      gap: var(--space-1);
      padding: var(--space-2);
      border-left: 3px solid var(--line);
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class DisputeFile {
  readonly reservationId = input.required<string>();

  private readonly files = inject(AdminRentalDisputesService);
  private readonly conversations = inject(AdminConversationsService);

  protected readonly file = signal<RentalDisputeFile | null>(null);
  protected readonly thread = signal<ConversationThread | null>(null);

  constructor() {
    effect(() => {
      const id = this.reservationId();
      untracked(() => {
        this.files.getRentalDisputeFile(id).subscribe({
          next: (found) => this.file.set(found),
          error: () => this.file.set(null),
        });
        this.conversations.getReservationConversation(id).subscribe({
          next: (found) => this.thread.set(found ?? null),
          error: () => this.thread.set(null),
        });
      });
    });
  }
}
