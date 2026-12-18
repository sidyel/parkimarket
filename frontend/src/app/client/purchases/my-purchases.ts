import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { Title } from '@angular/platform-browser';
import { Router, RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { Observable } from 'rxjs';
import {
  InitiatePaymentRequestChannelEnum,
  InitiatePaymentRequestTransactionTypeEnum,
  MePaymentsService,
  MePurchaseService,
  MeSaleService,
  PriceOfferItem,
  Purchase,
  PurchaseVoucherService,
  TestDriveItem,
} from '../../api';
import { openBlob } from '../../shared/files/open-blob';
import { FcfaPipe } from '../../shared/pipes/fcfa.pipe';
import { ReviewForm } from '../../shared/review-form';
import { saleError } from '../../shared/sale-errors';
import { Badge } from '../../shared/ui/badge/badge';
import { Button } from '../../shared/ui/button/button';

/** F-CLI-31 à F-CLI-35 : mes achats, mes offres et mes essais. */
@Component({
  selector: 'pm-my-purchases',
  imports: [Badge, Button, DatePipe, FcfaPipe, ReviewForm, RouterLink, TranslatePipe],
  styleUrl: '../reservations/reservations.scss',
  template: `
    <div class="mine pm-container">
      <h1 class="heading-1">{{ 'sales.mine.title' | translate }}</h1>
      @if (error(); as message) {
        <p class="mine__error" role="alert">{{ message }}</p>
      }

      @if (purchases().length === 0 && offers().length === 0 && drives().length === 0) {
        <p>{{ 'sales.mine.empty' | translate }}</p>
        <a routerLink="/voiture-a-vendre">{{ 'sales.mine.seeCars' | translate }}</a>
      }

      <ul class="mine__list">
        @for (p of purchases(); track p.id) {
          <li class="mine__item" data-purchase>
            <div class="mine__row">
              <span class="mine__title">{{ p.listingTitle }}</span>
              <pm-badge [variant]="tone(p.status)">{{
                'sales.status.' + p.status | translate
              }}</pm-badge>
            </div>
            <span class="mine__meta"
              >{{ p.parkingName }} · {{ p.finalPrice ?? p.price | fcfa }}</span
            >
            @if (p.depositAmount > 0) {
              <span class="mine__meta"
                >{{ 'sales.mine.deposit' | translate }} {{ p.depositAmount | fcfa }}</span
              >
            }
            @if (p.fundsState) {
              <span class="mine__meta" data-funds>{{
                'sales.funds.' + p.fundsState | translate
              }}</span>
            }
            @if (st(p) === 'BLOQUEE' && p.expiresAt) {
              <span class="mine__meta"
                >{{ 'sales.mine.until' | translate }}
                {{ p.expiresAt | date: 'd MMM y, HH:mm' }}</span
              >
            }
            @if (st(p) === 'CONCLUE' && p.balanceMode === 'DIRECT' && !p.balancePaid) {
              <span class="mine__meta"
                >{{ 'sales.mine.balanceDirect' | translate }} {{ p.balanceAmount | fcfa }}</span
              >
            }

            @if (st(p) === 'ACOMPTE_EN_ATTENTE') {
              <button pmButton variant="secondary" type="button" (click)="pay(p)">
                {{ 'sales.mine.payDeposit' | translate }}
              </button>
            }
            @if (st(p) === 'CONCLUE' && p.balanceMode === 'EN_LIGNE' && !p.balancePaid) {
              <button pmButton variant="secondary" type="button" data-pay-balance (click)="pay(p)">
                {{ 'sales.mine.payBalance' | translate }}
              </button>
            }
            @if (p.cashQuestionReference) {
              <p>{{ 'sales.mine.cashQuestion' | translate }} {{ p.cashQuestionAmount | fcfa }} ?</p>
              <div class="mine__row">
                <button pmButton variant="secondary" type="button" (click)="cash(p, true)">
                  {{ 'sales.mine.yes' | translate }}
                </button>
                <button pmButton variant="ghost" type="button" (click)="cash(p, false)">
                  {{ 'sales.mine.no' | translate }}
                </button>
              </div>
            }
            @if (
              st(p) === 'CONCLUE' && p.handoverDeclaredAt && !p.keysConfirmedAt && !p.disputedAt
            ) {
              <button pmButton variant="secondary" type="button" data-keys (click)="keys(p)">
                {{ 'sales.mine.keys' | translate }}
              </button>
              <button pmButton variant="ghost" type="button" data-dispute (click)="dispute(p)">
                {{ 'sales.mine.dispute' | translate }}
              </button>
            }
            @if (p.disputedAt) {
              <span class="mine__meta">{{ 'sales.mine.disputed' | translate }}</span>
            }
            @if (st(p) === 'CONCLUE') {
              <button pmButton variant="ghost" type="button" data-voucher (click)="voucher(p)">
                {{ 'sales.voucher' | translate }}
              </button>
            }
            @if (st(p) === 'CONCLUE' && p.keysConfirmedAt) {
              <pm-review-form type="VENTE" [transactionId]="p.id" />
            }
            @if (st(p) === 'BLOQUEE' || st(p) === 'ACOMPTE_EN_ATTENTE') {
              <button pmButton variant="ghost" type="button" data-desist (click)="desist(p)">
                {{ 'sales.mine.desist' | translate }}
              </button>
            }
            @if (
              st(p) === 'ANNULEE' && p.desistBy === 'PARKING' && p.depositOutcome === 'EN_ATTENTE'
            ) {
              <p>
                {{ 'sales.mine.contestUntil' | translate }}
                {{ p.contestUntil | date: 'd MMM y, HH:mm' }}
              </p>
              <button pmButton variant="secondary" type="button" (click)="contest(p)">
                {{ 'sales.mine.contest' | translate }}
              </button>
            }
          </li>
        }
        @for (o of offers(); track o.id) {
          <li class="mine__item" data-offer-item>
            <div class="mine__row">
              <span class="mine__title">{{ o.listingTitle }}</span>
              <pm-badge variant="neutral">{{
                'sales.offerStatus.' + o.status | translate
              }}</pm-badge>
            </div>
            <span class="mine__meta"
              >{{ 'sales.mine.yourOffer' | translate }} {{ o.amount | fcfa }}
              @if (o.counterAmount) {
                · {{ 'sales.mine.counter' | translate }} {{ o.counterAmount | fcfa }}
              }
              @if (o.agreedAmount) {
                · {{ 'sales.mine.agreed' | translate }} {{ o.agreedAmount | fcfa }}
              }
            </span>
            @if (st(o) === 'CONTRE_OFFRE') {
              <button pmButton variant="secondary" type="button" (click)="acceptCounter(o)">
                {{ 'sales.mine.acceptCounter' | translate }}
              </button>
            }
            @if (st(o) === 'EN_ATTENTE' || st(o) === 'CONTRE_OFFRE') {
              <button pmButton variant="ghost" type="button" (click)="cancelOffer(o)">
                {{ 'sales.mine.cancel' | translate }}
              </button>
            }
          </li>
        }
        @for (d of drives(); track d.id) {
          <li class="mine__item" data-drive-item>
            <div class="mine__row">
              <span class="mine__title">{{ d.listingTitle }}</span>
              <pm-badge variant="neutral">{{
                'sales.driveStatus.' + d.status | translate
              }}</pm-badge>
            </div>
            <span class="mine__meta">{{
              d.counterAt ?? d.proposedAt | date: 'EEE d MMM, HH:mm'
            }}</span>
            @if (st(d) === 'AUTRE_DATE') {
              <button pmButton variant="secondary" type="button" (click)="acceptDate(d)">
                {{ 'sales.mine.acceptDate' | translate }}
              </button>
            }
            @if (st(d) === 'DEMANDEE' || st(d) === 'AUTRE_DATE') {
              <button pmButton variant="ghost" type="button" (click)="cancelDrive(d)">
                {{ 'sales.mine.cancel' | translate }}
              </button>
            }
          </li>
        }
      </ul>
    </div>
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class MyPurchases {
  private readonly purchaseApi = inject(MePurchaseService);
  private readonly saleApi = inject(MeSaleService);
  private readonly paymentApi = inject(MePaymentsService);
  private readonly voucherApi = inject(PurchaseVoucherService);
  private readonly router = inject(Router);
  private readonly translate = inject(TranslateService);
  private readonly key = crypto.randomUUID();

  protected readonly purchases = signal<Purchase[]>([]);
  protected readonly offers = signal<PriceOfferItem[]>([]);
  protected readonly drives = signal<TestDriveItem[]>([]);
  protected readonly error = signal<string | null>(null);

  constructor() {
    inject(Title).setTitle(this.translate.instant('sales.mine.metaTitle'));
    this.load();
  }

  protected st(item: { status: string }): string {
    return item.status;
  }

  protected tone(status: string): 'verified' | 'pending' | 'danger' | 'neutral' {
    if (status === 'BLOQUEE' || status === 'CONCLUE') {
      return 'verified';
    }
    return status === 'ACOMPTE_EN_ATTENTE' ? 'pending' : 'neutral';
  }

  private load(): void {
    this.purchaseApi.listMyPurchases().subscribe((list) => this.purchases.set(list));
    this.saleApi.listMyOffers().subscribe((list) => this.offers.set(list));
    this.saleApi.listMyTestDrives().subscribe((list) => this.drives.set(list));
  }

  private act(call: Observable<unknown>): void {
    this.error.set(null);
    call.subscribe({
      next: () => this.load(),
      error: (failure) => this.error.set(saleError(this.translate, failure)),
    });
  }

  protected pay(p: Purchase): void {
    this.error.set(null);
    this.paymentApi
      .initiatePayment(`${this.key}-${p.id}-${p.status}`, {
        reservationId: p.id,
        channel: InitiatePaymentRequestChannelEnum.Wave,
        transactionType: InitiatePaymentRequestTransactionTypeEnum.Vente,
      })
      .subscribe({
        next: (payment) => {
          sessionStorage.setItem('pm.payment.return', '/mes-achats');
          const url = payment.checkoutUrl;
          if (url?.startsWith('/')) {
            void this.router.navigateByUrl(url);
          } else if (url) {
            window.location.assign(url);
          } else {
            this.load();
          }
        },
        error: (failure) => this.error.set(saleError(this.translate, failure)),
      });
  }

  protected voucher(p: Purchase): void {
    this.error.set(null);
    openBlob(this.voucherApi.downloadMyVoucher(p.id), (failure) =>
      this.error.set(saleError(this.translate, failure)),
    );
  }

  protected cash(p: Purchase, paid: boolean): void {
    this.act(this.purchaseApi.answerPurchaseCash(p.id, { paid }));
  }

  protected keys(p: Purchase): void {
    this.act(this.purchaseApi.confirmKeys(p.id));
  }

  protected dispute(p: Purchase): void {
    this.act(this.purchaseApi.disputeHandover(p.id, {}));
  }

  protected desist(p: Purchase): void {
    this.act(this.purchaseApi.desistPurchase(p.id));
  }

  protected contest(p: Purchase): void {
    this.act(this.purchaseApi.contestDesist(p.id));
  }

  protected acceptCounter(o: PriceOfferItem): void {
    this.act(this.saleApi.acceptCounterOffer(o.id));
  }

  protected cancelOffer(o: PriceOfferItem): void {
    this.act(this.saleApi.cancelOffer(o.id));
  }

  protected acceptDate(d: TestDriveItem): void {
    this.act(this.saleApi.acceptTestDriveOtherDate(d.id));
  }

  protected cancelDrive(d: TestDriveItem): void {
    this.act(this.saleApi.cancelTestDrive(d.id));
  }
}
