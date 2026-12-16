import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { Title } from '@angular/platform-browser';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { AdminReservation, AdminReservationsService } from '../../api';
import { errorMessage } from '../../core/errors/error-message';
import { problemCode } from '../../core/errors/problem';
import { FcfaPipe } from '../../shared/pipes/fcfa.pipe';

/** F-ADM-02 : la réservation et les paiements concernés par une alerte, en lecture seule. */
@Component({
  selector: 'pm-admin-reservation',
  imports: [DatePipe, FcfaPipe, RouterLink, TranslatePipe],
  template: `
    <section class="users" aria-labelledby="reservation-title">
      <a routerLink="/admin/a-traiter">{{ 'adminReservation.back' | translate }}</a>
      @if (failure(); as message) {
        <p class="users__alert" role="alert">{{ message }}</p>
      }
      @if (reservation(); as r) {
        <h1 id="reservation-title" class="users__title">
          {{ 'reservations.reference' | translate: { reference: r.reference } }}
        </h1>
        <ul class="users__panel users__list">
          <li class="users__item">
            <span class="users__name">{{ r.listingTitle }}</span>
            <span class="users__detail">{{ 'reservations.status.' + r.status | translate }}</span>
          </li>
          <li class="users__item">
            <span class="users__detail">
              {{ r.start | date: 'dd/MM/yyyy HH:mm' : 'Africa/Dakar' }} →
              {{ r.end | date: 'dd/MM/yyyy HH:mm' : 'Africa/Dakar' }}
            </span>
            <span class="users__detail">{{
              'booking.mode.' + r.paymentMode + '.title' | translate
            }}</span>
            <span class="users__detail">{{ r.totalAmount | fcfa }}</span>
          </li>
          <li class="users__item">
            <a [routerLink]="['/admin/etablissements', r.parkingId]">{{
              'adminAlerts.link.PARKING' | translate
            }}</a>
          </li>
        </ul>
        <h2 class="users__subtitle">{{ 'adminReservation.payments' | translate }}</h2>
        <ul class="users__panel users__list">
          @for (payment of r.payments; track payment.reference) {
            <li class="users__item">
              <span class="users__name">{{ payment.reference }}</span>
              <span class="users__detail">{{
                'adminReservation.status.' + payment.status | translate
              }}</span>
              <span class="users__detail">{{ payment.amount | fcfa }}</span>
              @if (payment.receivedAmount) {
                <span class="users__detail">{{
                  'adminReservation.received' | translate: { amount: payment.receivedAmount | fcfa }
                }}</span>
              }
              @if (payment.clientConfirmed === false) {
                <span class="users__detail">{{ 'adminReservation.contested' | translate }}</span>
              } @else if (payment.clientConfirmed) {
                <span class="users__detail">{{ 'adminReservation.confirmed' | translate }}</span>
              }
              @if (payment.receiptRejected) {
                <span class="users__detail">{{ 'adminReservation.rejected' | translate }}</span>
              }
            </li>
          } @empty {
            <li class="users__item">{{ 'admin.inbox.nothing' | translate }}</li>
          }
        </ul>
      } @else if (!failure()) {
        <p role="status">{{ 'establishments.loading' | translate }}</p>
      }
    </section>
  `,
  styleUrl: '../users/users.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AdminReservationPage {
  protected readonly reservation = signal<AdminReservation | null>(null);
  protected readonly failure = signal<string | null>(null);

  constructor() {
    const translate = inject(TranslateService);
    inject(Title).setTitle(translate.instant('adminReservation.metaTitle'));
    inject(AdminReservationsService)
      .getAdminReservation(inject(ActivatedRoute).snapshot.paramMap.get('id') ?? '')
      .subscribe({
        next: (reservation) => this.reservation.set(reservation),
        error: (error: unknown) => this.failure.set(errorMessage(translate, problemCode(error))),
      });
  }
}
