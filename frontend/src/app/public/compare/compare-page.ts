import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { Title } from '@angular/platform-browser';
import { RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { PublicListing, PublicListingsService } from '../../api';
import { CompareSelection } from '../../core/compare/compare-selection';
import { errorMessage } from '../../core/errors/error-message';
import { problemCode } from '../../core/errors/problem';
import { FcfaPipe } from '../../shared/pipes/fcfa.pipe';

interface Row {
  readonly key: string;
  readonly value: (item: PublicListing) => string | number | null | undefined;
  readonly money?: boolean;
  readonly yesNo?: boolean;
}

/**
 * F-CLI-18 : jusqu'à 3 véhicules côte à côte, de la même offre. Sur un petit écran la colonne des libellés reste
 * collée à gauche et les véhicules défilent : la page ne déborde jamais (utilisable dès 360 px).
 */
@Component({
  selector: 'pm-compare-page',
  imports: [FcfaPipe, RouterLink, TranslatePipe],
  templateUrl: './compare-page.html',
  styleUrl: './compare-page.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ComparePage {
  private readonly api = inject(PublicListingsService);
  private readonly translate = inject(TranslateService);
  protected readonly selection = inject(CompareSelection);

  protected readonly items = signal<readonly PublicListing[] | null>(null);
  protected readonly error = signal<string | null>(null);

  private readonly rental: readonly Row[] = [
    { key: 'price', value: (i) => i.rental?.pricePerDay, money: true },
    { key: 'weekly', value: (i) => i.rental?.pricePerWeek, money: true },
    { key: 'chauffeur', value: (i) => i.rental?.chauffeurPricePerDay, money: true },
    { key: 'deposit', value: (i) => i.rental?.deposit, money: true },
    { key: 'minDays', value: (i) => i.rental?.minDays },
    { key: 'maxDays', value: (i) => i.rental?.maxDays },
  ];
  private readonly sale: readonly Row[] = [
    { key: 'price', value: (i) => i.sale?.price, money: true },
    { key: 'negotiable', value: (i) => (i.sale ? Number(i.sale.negotiable) : null), yesNo: true },
    { key: 'condition', value: (i) => i.sale?.condition },
    { key: 'warranty', value: (i) => i.sale?.warrantyMonths },
  ];
  private readonly common: readonly Row[] = [
    { key: 'place', value: (i) => `${i.parking.name}, ${i.parking.cityName}` },
    { key: 'verified', value: (i) => Number(i.parking.verified), yesNo: true },
    { key: 'category', value: (i) => i.vehicle.categoryName },
    { key: 'year', value: (i) => i.vehicle.year },
    { key: 'mileage', value: (i) => i.vehicle.mileage },
    { key: 'fuel', value: (i) => i.vehicle.fuel },
    { key: 'gearbox', value: (i) => i.vehicle.gearbox },
    { key: 'seats', value: (i) => i.vehicle.seats },
    { key: 'doors', value: (i) => i.vehicle.doors },
    {
      key: 'airConditioning',
      value: (i) => (i.vehicle.airConditioning == null ? null : Number(i.vehicle.airConditioning)),
      yesNo: true,
    },
    { key: 'documents', value: (i) => Number(i.vehicle.documentsVerified), yesNo: true },
  ];

  protected readonly rows = computed<readonly Row[]>(() => {
    const first = this.items()?.[0];
    return [...(String(first?.type) === 'VENTE' ? this.sale : this.rental), ...this.common];
  });

  constructor() {
    inject(Title).setTitle(this.translate.instant('compare.metaTitle'));
    this.load();
  }

  protected load(): void {
    const ids = this.selection.items().map((item) => item.id);
    if (ids.length === 0) {
      this.items.set([]);
      return;
    }
    this.error.set(null);
    this.api.comparePublicListings(ids).subscribe({
      next: (list) => {
        this.items.set(list);
        // Une annonce retirée entre-temps disparaît aussi de la sélection.
        this.selection.keepOnly(list.map((item) => item.id));
      },
      error: (failure: unknown) => {
        this.items.set([]);
        this.error.set(errorMessage(this.translate, problemCode(failure)));
      },
    });
  }

  protected drop(id: string): void {
    this.selection.remove(id);
    this.items.update((list) => (list ?? []).filter((item) => item.id !== id));
  }

  protected isMissing(value: string | number | null | undefined): boolean {
    return value === null || value === undefined || value === '';
  }
}
