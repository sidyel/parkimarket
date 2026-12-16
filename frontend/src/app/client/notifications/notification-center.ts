import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Title } from '@angular/platform-browser';
import { RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import {
  ManagerInvitationToAnswer,
  MeManagerInvitationsService,
  MeNotificationsService,
  NotificationCenter,
  NotificationItem,
} from '../../api';
import { AuthSession } from '../../core/auth/auth-session';
import { Button } from '../../shared/ui/button/button';
import { CashQuestion } from '../reservations/cash-question/cash-question';

/**
 * F-CLI-55, 13.2 : le centre de notifications (toujours actif) et le choix des canaux SMS et e-mail. Les
 * messages de sécurité (code reçu, alerte de connexion) ne se coupent pas.
 */
@Component({
  selector: 'pm-notification-center',
  imports: [Button, CashQuestion, DatePipe, FormsModule, RouterLink, TranslatePipe],
  templateUrl: './notification-center.html',
  styleUrl: './notification-center.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class NotificationCenterPage {
  private readonly api = inject(MeNotificationsService);
  private readonly invitationsApi = inject(MeManagerInvitationsService);
  private readonly session = inject(AuthSession);
  private readonly translate = inject(TranslateService);

  protected readonly center = signal<NotificationCenter | null>(null);
  protected readonly sms = signal(true);
  protected readonly email = signal(true);
  protected readonly saved = signal(false);
  protected readonly invitations = signal<ManagerInvitationToAnswer[]>([]);
  protected readonly answered = signal<'accepted' | 'refused' | 'failed' | null>(null);

  constructor() {
    inject(Title).setTitle(this.translate.instant('notifications.metaTitle'));
    this.load();
    this.loadInvitations();
    this.api.getNotificationPreferences().subscribe({
      next: (preferences) => {
        this.sms.set(preferences.sms);
        this.email.set(preferences.email);
      },
      error: () => undefined,
    });
  }

  private load(): void {
    this.api.getNotificationCenter().subscribe({
      next: (center) => this.center.set(center),
      error: () => this.center.set({ unread: 0, items: [] }),
    });
  }

  private loadInvitations(): void {
    this.invitationsApi.listMyManagerInvitations().subscribe({
      next: (invitations) => this.invitations.set(invitations),
      error: () => this.invitations.set([]),
    });
  }

  /** F-PRO-04 : la personne invitée n'est rattachée à l'établissement qu'après avoir accepté. */
  protected answer(id: string, accept: boolean): void {
    this.answered.set(null);
    const call = accept
      ? this.invitationsApi.acceptManagerInvitation(id)
      : this.invitationsApi.refuseManagerInvitation(id);
    call.subscribe({
      next: () => {
        this.answered.set(accept ? 'accepted' : 'refused');
        this.loadInvitations();
        if (accept) {
          // Le rôle de gestionnaire vient d'être donné : la session le reprend pour ouvrir l'espace.
          this.session.refresh().subscribe();
        }
      },
      error: () => {
        this.answered.set('failed');
        this.loadInvitations();
      },
    });
  }

  protected readAll(): void {
    this.api.readAllNotifications().subscribe({ next: () => this.load() });
  }

  /** 8.4, étape 5 : la réservation sur laquelle porte une demande de confirmation d'encaissement. */
  protected cashReservation(item: NotificationItem): string | null {
    const match = /^\/mes-reservations\/([0-9a-f-]+)$/.exec(item.link ?? '');
    return item.type === 'CASH_CONFIRMATION_REQUESTED' && match ? match[1] : null;
  }

  protected open(id: string): void {
    this.api.readNotification(id).subscribe({ next: () => this.load() });
  }

  protected change(channel: 'sms' | 'email', value: boolean): void {
    (channel === 'sms' ? this.sms : this.email).set(value);
    this.saved.set(false);
    this.api
      .saveNotificationPreferences({ sms: this.sms(), email: this.email() })
      .subscribe({ next: () => this.saved.set(true) });
  }
}
