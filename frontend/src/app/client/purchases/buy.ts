import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Title } from '@angular/platform-browser';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { Observable } from 'rxjs';
import {
  InitiatePaymentRequestChannelEnum,
  InitiatePaymentRequestTransactionTypeEnum,
  MePaymentsService,
  MePurchaseService,
  MeSaleService,
  PublicListing,
  PublicListingsService,
} from '../../api';
import { Tracking } from '../../core/tracking/tracking';
import { FcfaPipe } from '../../shared/pipes/fcfa.pipe';
import { saleError } from '../../shared/sale-errors';
import { Button } from '../../shared/ui/button/button';

/**
 * F-CLI-31, F-CLI-32, F-CLI-33 : demander un essai, proposer un prix, bloquer le véhicule. Un seul bouton terracotta :
 * « Bloquer ce véhicule ». L'essai et l'offre sont facultatifs et se font en une ligne chacun.
 */
@Component({
  selector: 'pm-buy',
  imports: [Button, FcfaPipe, FormsModule, RouterLink, TranslatePipe],
  styleUrl: '../reservations/reservations.scss',
  template: `
    <div class="mine pm-container">
      @if (listing(); as item) {
        <h1 class="heading-1">{{ item.title }}</h1>
        <p>
          <strong>{{ item.sale?.price | fcfa }}</strong>
          @if (item.sale?.negotiable) {
            · {{ 'sales.buy.negotiable' | translate }}
          }
        </p>
        @if (error(); as message) {
          <p class="mine__error" role="alert">{{ message }}</p>
        }
        @if (done(); as text) {
          <p class="mine__item" role="status" data-done>{{ text }}</p>
          <a pmButton variant="secondary" block routerLink="/mes-achats">{{
            'sales.buy.seeMine' | translate
          }}</a>
        } @else {
          <section class="mine__item">
            <h2 class="heading-3">{{ 'sales.buy.blockTitle' | translate }}</h2>
            <p>{{ 'sales.buy.blockText' | translate }}</p>
            @if (deposit() > 0) {
              <p>
                {{ 'sales.buy.deposit' | translate }} <strong>{{ deposit() | fcfa }}</strong>
              </p>
              <label class="mine__row">
                <input
                  type="checkbox"
                  name="terms"
                  data-terms
                  [ngModel]="terms()"
                  (ngModelChange)="terms.set($event)"
                />
                <span>{{ 'sales.buy.terms' | translate }}</span>
              </label>
            }
            <button
              pmButton
              variant="accent"
              block
              type="button"
              data-block
              [disabled]="busy() || (deposit() > 0 && !terms())"
              (click)="block(item)"
            >
              {{ 'sales.buy.block' | translate }}
            </button>
          </section>

          <section class="mine__item">
            <h2 class="heading-3">{{ 'sales.buy.driveTitle' | translate }}</h2>
            <label for="drive-at">{{ 'sales.buy.driveAt' | translate }}</label>
            <input
              id="drive-at"
              class="pm-input"
              type="datetime-local"
              name="drive"
              [ngModel]="driveAt()"
              (ngModelChange)="driveAt.set($event)"
            />
            <button
              pmButton
              variant="secondary"
              block
              type="button"
              data-drive
              [disabled]="busy() || !driveAt()"
              (click)="requestDrive(item)"
            >
              {{ 'sales.buy.drive' | translate }}
            </button>
          </section>

          @if (item.sale?.negotiable) {
            <section class="mine__item">
              <h2 class="heading-3">{{ 'sales.buy.offerTitle' | translate }}</h2>
              <label for="offer-amount">{{ 'sales.buy.offerAmount' | translate }}</label>
              <input
                id="offer-amount"
                class="pm-input"
                type="number"
                inputmode="numeric"
                min="1"
                name="offer"
                [ngModel]="offer()"
                (ngModelChange)="offer.set($event)"
              />
              <button
                pmButton
                variant="secondary"
                block
                type="button"
                data-offer
                [disabled]="busy() || !offer()"
                (click)="makeOffer(item)"
              >
                {{ 'sales.buy.offer' | translate }}
              </button>
            </section>
          }
        }
      } @else if (missing()) {
        <p>{{ 'sales.buy.missing' | translate }}</p>
      }
    </div>
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Buy {
  private readonly listings = inject(PublicListingsService);
  private readonly purchases = inject(MePurchaseService);
  private readonly sales = inject(MeSaleService);
  private readonly payments = inject(MePaymentsService);
  private readonly router = inject(Router);
  private readonly translate = inject(TranslateService);
  private readonly tracking = inject(Tracking);
  private readonly key = crypto.randomUUID();

  protected readonly listing = signal<PublicListing | null>(null);
  protected readonly missing = signal(false);
  protected readonly busy = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly done = signal<string | null>(null);
  protected readonly terms = signal(false);
  protected readonly driveAt = signal('');
  protected readonly offer = signal<number | null>(null);
  protected readonly deposit = computed(() => this.listing()?.sale?.depositAmount ?? 0);

  constructor() {
    inject(Title).setTitle(this.translate.instant('sales.buy.metaTitle'));
    const code = inject(ActivatedRoute).snapshot.paramMap.get('code') ?? '';
    this.listings.getPublicListingByCode(code).subscribe({
      next: (listing) => (listing.sale ? this.listing.set(listing) : this.missing.set(true)),
      error: () => this.missing.set(true),
    });
  }

  protected block(item: PublicListing): void {
    this.run(
      this.purchases.blockVehicle({ listingId: item.id, termsAccepted: this.terms() }),
      (purchase) => {
        this.tracking.event(
          'generate_lead',
          { listing_id: item.id, lead_type: 'purchase_hold' },
          `lead-${purchase.id}`,
        );
        if ((purchase.status as string) === 'ACOMPTE_EN_ATTENTE') {
          this.pay(purchase.id);
        } else {
          this.done.set(this.translate.instant('sales.buy.blocked'));
        }
      },
    );
  }

  private pay(id: string): void {
    this.busy.set(true);
    this.payments
      .initiatePayment(`${this.key}-${id}`, {
        reservationId: id,
        channel: InitiatePaymentRequestChannelEnum.Wave,
        transactionType: InitiatePaymentRequestTransactionTypeEnum.Vente,
      })
      .subscribe({
        next: (payment) => {
          this.busy.set(false);
          sessionStorage.setItem('pm.payment.return', '/mes-achats');
          const url = payment.checkoutUrl;
          if (!url) {
            void this.router.navigateByUrl('/mes-achats');
          } else if (url.startsWith('/')) {
            void this.router.navigateByUrl(url);
          } else {
            window.location.assign(url);
          }
        },
        error: (failure) => this.fail(failure),
      });
  }

  protected requestDrive(item: PublicListing): void {
    this.run(
      this.sales.requestTestDrive({
        listingId: item.id,
        proposedAt: new Date(this.driveAt()).toISOString(),
      }),
      (drive) => {
        this.tracking.event(
          'generate_lead',
          { listing_id: item.id, lead_type: 'test_drive' },
          `lead-${drive.id}`,
        );
        this.done.set(this.translate.instant('sales.buy.driveSent'));
      },
    );
  }

  protected makeOffer(item: PublicListing): void {
    this.run(
      this.sales.makeOffer({ listingId: item.id, amount: Number(this.offer()) }),
      (offer) => {
        this.tracking.event(
          'generate_lead',
          { listing_id: item.id, lead_type: 'offer' },
          `lead-${offer.id}`,
        );
        this.done.set(this.translate.instant('sales.buy.offerSent'));
      },
    );
  }

  private run<T>(call: Observable<T>, then: (value: T) => void): void {
    this.error.set(null);
    this.busy.set(true);
    call.subscribe({
      next: (value) => {
        this.busy.set(false);
        then(value);
      },
      error: (failure) => this.fail(failure),
    });
  }

  private fail(failure: unknown): void {
    this.busy.set(false);
    this.error.set(saleError(this.translate, failure));
  }
}
