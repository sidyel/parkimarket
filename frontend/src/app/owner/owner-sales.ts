import { DatePipe } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  computed,
  effect,
  inject,
  signal,
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { Observable } from 'rxjs';
import {
  AffectedRental,
  OwnerPurchaseService,
  PurchaseVoucherService,
  OwnerSaleService,
  PriceOfferItem,
  Purchase,
  TestDriveItem,
} from '../api';
import { FcfaPipe } from '../shared/pipes/fcfa.pipe';
import { openBlob } from '../shared/files/open-blob';
import { saleError } from '../shared/sale-errors';
import { Badge } from '../shared/ui/badge/badge';
import { Button } from '../shared/ui/button/button';
import { OwnerContext } from './owner-context';

/** F-PRO-40 à F-PRO-42 : essais, offres et achats de l'établissement choisi. */
@Component({
  selector: 'pm-owner-sales',
  imports: [Badge, Button, DatePipe, FcfaPipe, FormsModule, TranslatePipe],
  styleUrl: '../client/reservations/reservations.scss',
  template: `
    <div class="mine">
      <h1 class="heading-1">{{ 'sales.owner.title' | translate }}</h1>
      @if (error(); as message) {
        <p class="mine__error" role="alert">{{ message }}</p>
      }
      @if (purchases().length + offers().length + drives().length === 0) {
        <p>{{ 'sales.owner.empty' | translate }}</p>
      }
      <ul class="mine__list">
        @for (p of purchases(); track p.id) {
          <li class="mine__item" data-purchase>
            <div class="mine__row">
              <span class="mine__title">{{ p.listingTitle }}</span>
              <pm-badge variant="neutral">{{ 'sales.status.' + p.status | translate }}</pm-badge>
            </div>
            <span class="mine__meta"
              >{{ p.clientName }} · {{ p.finalPrice ?? p.price | fcfa }}
              @if (p.depositAmount > 0) {
                · {{ 'sales.mine.deposit' | translate }} {{ p.depositAmount | fcfa }}
              }
            </span>
            @if (p.expiresAt && st(p) === 'BLOQUEE') {
              <span class="mine__meta"
                >{{ 'sales.mine.until' | translate }}
                {{ p.expiresAt | date: 'd MMM y, HH:mm' }}</span
              >
            }
            @if (st(p) === 'BLOQUEE') {
              @if (concluding() === p.id) {
                <div class="mine__cancel" data-conclude-form>
                  <label for="final-price">{{ 'sales.owner.finalPrice' | translate }}</label>
                  <input
                    id="final-price"
                    class="pm-input"
                    type="number"
                    inputmode="numeric"
                    name="final"
                    [ngModel]="finalPrice()"
                    (ngModelChange)="finalPrice.set($event)"
                  />
                  <label class="mine__row">
                    <input
                      type="checkbox"
                      name="online"
                      [ngModel]="online()"
                      (ngModelChange)="online.set($event)"
                    />
                    <span>{{ 'sales.owner.balanceOnline' | translate }}</span>
                  </label>
                  @if (affected().length > 0) {
                    <p role="alert" data-warning>
                      {{ 'sales.owner.cancelsRentals' | translate: { count: affected().length } }}
                    </p>
                    <label class="mine__row">
                      <input
                        type="checkbox"
                        name="ack"
                        [ngModel]="ack()"
                        (ngModelChange)="ack.set($event)"
                      />
                      <span>{{ 'sales.owner.understood' | translate }}</span>
                    </label>
                  }
                  <button
                    pmButton
                    variant="secondary"
                    type="button"
                    data-conclude
                    [disabled]="affected().length > 0 && !ack()"
                    (click)="conclude(p)"
                  >
                    {{ 'sales.owner.conclude' | translate }}
                  </button>
                  <button pmButton variant="ghost" type="button" (click)="concluding.set(null)">
                    {{ 'sales.owner.back' | translate }}
                  </button>
                </div>
              } @else {
                <button
                  pmButton
                  variant="secondary"
                  type="button"
                  data-open-conclude
                  (click)="openConclude(p)"
                >
                  {{ 'sales.owner.conclude' | translate }}
                </button>
                <button pmButton variant="ghost" type="button" (click)="desist(p)">
                  {{ 'sales.owner.desist' | translate }}
                </button>
              }
            }
            @if (st(p) === 'CONCLUE') {
              <button pmButton variant="ghost" type="button" data-voucher (click)="voucher(p)">
                {{ 'sales.voucher' | translate }}
              </button>
              @if (p.balanceMode === 'DIRECT' && !p.balancePaid) {
                <button pmButton variant="secondary" type="button" data-cash (click)="cash(p)">
                  {{ 'sales.owner.cash' | translate }} ({{ p.balanceAmount | fcfa }})
                </button>
              }
              @if (p.balanceMode === 'EN_LIGNE' && !p.balancePaid) {
                <span class="mine__meta">{{ 'sales.owner.waitingBalance' | translate }}</span>
              }
              @if (p.balancePaid && !p.handoverDeclaredAt) {
                <button
                  pmButton
                  variant="secondary"
                  type="button"
                  data-handover
                  (click)="handover(p)"
                >
                  {{ 'sales.owner.handover' | translate }}
                </button>
              }
              @if (p.fundsState) {
                <span class="mine__meta">{{ 'sales.funds.' + p.fundsState | translate }}</span>
              }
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
              >{{ o.clientName }} · {{ o.amount | fcfa }} / {{ o.listedPrice | fcfa }}</span
            >
            @if (st(o) === 'EN_ATTENTE') {
              <button
                pmButton
                variant="secondary"
                type="button"
                data-accept-offer
                (click)="acceptOffer(o)"
              >
                {{ 'sales.owner.accept' | translate }}
              </button>
              <button pmButton variant="ghost" type="button" (click)="refuseOffer(o)">
                {{ 'sales.owner.refuse' | translate }}
              </button>
              <div class="mine__row">
                <input
                  class="pm-input"
                  type="number"
                  inputmode="numeric"
                  [name]="'counter-' + o.id"
                  [attr.aria-label]="'sales.owner.counterAmount' | translate"
                  [ngModel]="counters()[o.id]"
                  (ngModelChange)="setCounter(o.id, $event)"
                />
                <button pmButton variant="ghost" type="button" (click)="counter(o)">
                  {{ 'sales.owner.counter' | translate }}
                </button>
              </div>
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
            <span class="mine__meta"
              >{{ d.clientName }} ·
              {{ d.counterAt ?? d.proposedAt | date: 'EEE d MMM, HH:mm' }}</span
            >
            @if (st(d) === 'DEMANDEE') {
              <button
                pmButton
                variant="secondary"
                type="button"
                data-confirm-drive
                (click)="confirmDrive(d)"
              >
                {{ 'sales.owner.confirmDrive' | translate }}
              </button>
              <button pmButton variant="ghost" type="button" (click)="refuseDrive(d)">
                {{ 'sales.owner.refuse' | translate }}
              </button>
            }
          </li>
        }
      </ul>

      <section class="mine__item">
        <h2 class="heading-3">{{ 'sales.owner.holdTitle' | translate }}</h2>
        <p class="mine__meta">{{ 'sales.owner.holdHint' | translate }}</p>
        <div class="mine__row">
          <input
            class="pm-input"
            type="number"
            inputmode="numeric"
            name="hold"
            [attr.aria-label]="'sales.owner.holdTitle' | translate"
            [ngModel]="holdHours()"
            (ngModelChange)="holdHours.set($event)"
          />
          <button pmButton variant="secondary" type="button" data-save-hold (click)="saveHold()">
            {{ 'sales.owner.save' | translate }}
          </button>
        </div>
      </section>
    </div>
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class OwnerSales {
  private readonly purchaseApi = inject(OwnerPurchaseService);
  private readonly saleApi = inject(OwnerSaleService);
  private readonly purchaseVoucherApi = inject(PurchaseVoucherService);
  private readonly context = inject(OwnerContext);
  private readonly translate = inject(TranslateService);

  protected readonly purchases = signal<Purchase[]>([]);
  protected readonly offers = signal<PriceOfferItem[]>([]);
  protected readonly drives = signal<TestDriveItem[]>([]);
  protected readonly error = signal<string | null>(null);
  protected readonly concluding = signal<string | null>(null);
  protected readonly finalPrice = signal<number | null>(null);
  protected readonly online = signal(false);
  protected readonly ack = signal(false);
  protected readonly affected = signal<AffectedRental[]>([]);
  protected readonly counters = signal<Record<string, number | null>>({});
  protected readonly holdHours = signal<number | null>(null);
  private readonly parking = computed(() => this.context.selectedId());

  constructor() {
    effect(() => {
      if (this.parking()) {
        this.load();
      }
    });
  }

  protected st(item: { status: string }): string {
    return item.status;
  }

  private id(): string {
    return this.parking() ?? '';
  }

  private load(): void {
    this.purchaseApi.listParkingPurchases(this.id()).subscribe((list) => this.purchases.set(list));
    this.saleApi.listParkingOffers(this.id()).subscribe((list) => this.offers.set(list));
    this.saleApi.listParkingTestDrives(this.id()).subscribe((list) => this.drives.set(list));
    this.purchaseApi
      .getPurchaseHoldSetting(this.id())
      .subscribe((setting) => this.holdHours.set(setting.hours ?? null));
  }

  private act(call: Observable<unknown>): void {
    this.error.set(null);
    call.subscribe({
      next: () => this.load(),
      error: (failure) => this.error.set(saleError(this.translate, failure)),
    });
  }

  protected openConclude(p: Purchase): void {
    this.concluding.set(p.id);
    this.finalPrice.set(p.price);
    this.online.set(false);
    this.ack.set(false);
    this.affected.set([]);
    this.purchaseApi
      .listRentalsCancelledBySale(this.id(), p.id)
      .subscribe((list) => this.affected.set(list));
  }

  protected conclude(p: Purchase): void {
    const price = Number(this.finalPrice());
    this.concluding.set(null);
    this.act(
      this.purchaseApi.concludeSale(this.id(), p.id, {
        finalPrice: price > 0 && price !== p.price ? price : undefined,
        online: this.online(),
        cancelRentals: this.ack(),
      }),
    );
  }

  protected cash(p: Purchase): void {
    this.act(this.purchaseApi.saleCashReceived(this.id(), p.id));
  }

  protected handover(p: Purchase): void {
    this.act(this.purchaseApi.declareSaleHandover(this.id(), p.id));
  }

  protected voucher(p: Purchase): void {
    this.error.set(null);
    openBlob(this.purchaseVoucherApi.downloadPurchaseVoucher(this.id(), p.id), (failure) =>
      this.error.set(saleError(this.translate, failure)),
    );
  }

  protected desist(p: Purchase): void {
    this.act(this.purchaseApi.declareClientDesist(this.id(), p.id, {}));
  }

  protected acceptOffer(o: PriceOfferItem): void {
    this.act(this.saleApi.acceptOffer(this.id(), o.id));
  }

  protected refuseOffer(o: PriceOfferItem): void {
    this.act(this.saleApi.refuseOffer(this.id(), o.id));
  }

  protected setCounter(id: string, value: number | null): void {
    this.counters.update((current) => ({ ...current, [id]: value }));
  }

  protected counter(o: PriceOfferItem): void {
    const amount = Number(this.counters()[o.id]);
    if (amount > 0) {
      this.act(this.saleApi.counterOffer(this.id(), o.id, { amount }));
    }
  }

  protected confirmDrive(d: TestDriveItem): void {
    this.act(this.saleApi.confirmTestDrive(this.id(), d.id));
  }

  protected refuseDrive(d: TestDriveItem): void {
    this.act(this.saleApi.refuseTestDrive(this.id(), d.id));
  }

  protected saveHold(): void {
    const hours = Number(this.holdHours());
    this.act(
      this.purchaseApi.setPurchaseHoldSetting(this.id(), { hours: hours > 0 ? hours : undefined }),
    );
  }
}
