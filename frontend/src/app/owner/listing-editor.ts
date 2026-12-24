import { Location } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { FormArray, FormControl, FormGroup, ReactiveFormsModule } from '@angular/forms';
import { Title } from '@angular/platform-browser';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { Observable, switchMap, tap } from 'rxjs';
import {
  Listing,
  ListingInput,
  ListingOptionInputPricingUnitEnum,
  NewListingTypeEnum,
  OwnerListingsService,
  OwnerVehiclesService,
  SaleInputConditionEnum,
  Vehicle,
} from '../api';
import { errorMessage } from '../core/errors/error-message';
import { problemCode } from '../core/errors/problem';
import { Button } from '../shared/ui/button/button';
import { Field } from '../shared/ui/field/field';
import { FieldControl } from '../shared/ui/field/field-control';

const text = () => new FormControl('', { nonNullable: true });
const flag = () => new FormControl(false, { nonNullable: true });

function optionForm(name = '', price = '', pricingUnit = 'PAR_JOUR') {
  return new FormGroup({
    name: new FormControl(name, { nonNullable: true }),
    price: new FormControl(price, { nonNullable: true }),
    pricingUnit: new FormControl(pricingUnit, { nonNullable: true }),
  });
}

function seasonForm(name = '', startsOn = '', endsOn = '', price = '') {
  return new FormGroup({
    name: new FormControl(name, { nonNullable: true }),
    startsOn: new FormControl(startsOn, { nonNullable: true }),
    endsOn: new FormControl(endsOn, { nonNullable: true }),
    price: new FormControl(price, { nonNullable: true }),
  });
}

/** F-PRO-20, F-PRO-21 : formulaire court, seul le prix est obligatoire. */
@Component({
  selector: 'pm-listing-editor',
  imports: [Button, Field, FieldControl, ReactiveFormsModule, RouterLink, TranslatePipe],
  templateUrl: './listing-editor.html',
  styleUrls: ['../client/establishments/establishments.scss', './vehicle-editor.scss'],
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ListingEditor {
  private readonly api = inject(OwnerListingsService);
  private readonly vehicles = inject(OwnerVehiclesService);
  private readonly translate = inject(TranslateService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  private readonly location = inject(Location);

  protected readonly listing = signal<Listing | null>(null);
  protected readonly vehicle = signal<Vehicle | null>(null);
  protected readonly type = signal<'LOCATION' | 'VENTE'>('LOCATION');
  protected readonly failure = signal<string | null>(null);
  protected readonly notice = signal<string | null>(null);
  protected readonly priceError = signal<string | null>(null);
  protected readonly busy = signal(false);
  protected readonly confirming = signal(false);
  /** Publier a un sens pour un brouillon, une annonce refusée ou suspendue par son propriétaire. */
  protected readonly publishable = computed(() => {
    const current = this.listing();
    return (
      !current ||
      current.status === 'BROUILLON' ||
      current.status === 'REFUSEE' ||
      (current.status === 'SUSPENDUE' && !current.suspendedByAdmin)
    );
  });

  protected readonly form = new FormGroup({
    title: text(),
    description: text(),
    price: text(),
    pricePerWeek: text(),
    pricePerMonth: text(),
    chauffeurPrice: text(),
    deposit: text(),
    minDays: text(),
    maxDays: text(),
    options: new FormArray<ReturnType<typeof optionForm>>([]),
    seasons: new FormArray<ReturnType<typeof seasonForm>>([]),
    negotiable: flag(),
    condition: text(),
    warrantyMonths: text(),
    history: text(),
  });

  constructor() {
    inject(Title).setTitle(this.translate.instant('listings.metaTitle'));
    const id = this.route.snapshot.paramMap.get('id');
    if (id) {
      this.api.getListing(id).subscribe({
        next: (listing) => this.fill(listing),
        error: (error: unknown) => this.fail(error),
      });
      return;
    }
    const query = this.route.snapshot.queryParamMap;
    this.type.set(query.get('type') === 'VENTE' ? 'VENTE' : 'LOCATION');
    this.vehicles.getVehicle(query.get('vehicule') ?? '').subscribe({
      next: (vehicle) => {
        this.vehicle.set(vehicle);
        this.form.controls.condition.setValue(vehicle.unregistered ? 'NEUF' : 'OCCASION');
      },
      error: (error: unknown) => this.fail(error),
    });
  }

  protected addOption(): void {
    this.form.controls.options.push(optionForm());
  }

  /** F-PRO-23 : tarif saisonnier. */
  protected addSeason(): void {
    this.form.controls.seasons.push(seasonForm());
  }

  protected removeSeason(index: number): void {
    this.form.controls.seasons.removeAt(index);
  }

  protected removeOption(index: number): void {
    this.form.controls.options.removeAt(index);
  }

  protected save(): void {
    this.run(this.persist(), 'listings.saved');
  }

  protected publish(): void {
    this.run(
      this.persist().pipe(switchMap((saved) => this.api.submitListing(saved.id))),
      'listings.submitted',
    );
  }

  protected suspend(): void {
    this.run(this.api.suspendListing(this.listing()!.id), 'listings.suspended');
  }

  protected archive(): void {
    this.confirming.set(false);
    this.api.archiveListing(this.listing()!.id).subscribe({
      next: () => void this.router.navigate(['/espace/annonces']),
      error: (error: unknown) => this.fail(error),
    });
  }

  private persist(): Observable<Listing> {
    const current = this.listing();
    if (current) {
      return this.api.updateListing(current.id, this.input());
    }
    return this.api
      .createListing({
        vehicleId: this.vehicle()!.id,
        type: this.type() as NewListingTypeEnum,
        content: this.input(),
      })
      .pipe(
        // Le brouillon existe même si la publication échoue ensuite.
        tap((created) => {
          this.listing.set(created);
          this.location.replaceState(`/espace/annonces/${created.id}`);
        }),
      );
  }

  private input(): ListingInput {
    const value = this.form.getRawValue();
    // Un champ numérique renvoie un nombre, ou null une fois vidé.
    const number = (entry: unknown) =>
      entry === null || String(entry).trim() === '' ? undefined : Number(entry);
    const common = {
      title: value.title || undefined,
      description: value.description || undefined,
    };
    if (this.type() === 'VENTE') {
      return {
        ...common,
        sale: {
          price: number(value.price)!,
          negotiable: value.negotiable,
          condition: (value.condition || undefined) as SaleInputConditionEnum | undefined,
          warrantyMonths: number(value.warrantyMonths),
          maintenanceHistory: value.history || undefined,
          depositAmount: number(value.deposit),
        },
      };
    }
    return {
      ...common,
      rental: {
        pricePerDay: number(value.price)!,
        pricePerWeek: number(value.pricePerWeek),
        pricePerMonth: number(value.pricePerMonth),
        chauffeurPricePerDay: number(value.chauffeurPrice),
        deposit: number(value.deposit),
        minDays: number(value.minDays),
        maxDays: number(value.maxDays),
        options: value.options
          .filter((option) => option.name.trim())
          .map((option) => ({
            name: option.name,
            price: number(option.price) ?? 0,
            pricingUnit: option.pricingUnit as ListingOptionInputPricingUnitEnum,
          })),
        // F-PRO-23 : une période n'existe qu'avec ses deux dates et son prix.
        seasons: value.seasons
          .filter((season) => season.startsOn && season.endsOn && number(season.price))
          .map((season) => ({
            name: season.name.trim() || undefined,
            startsOn: season.startsOn,
            endsOn: season.endsOn,
            pricePerDay: number(season.price)!,
          })),
      },
    };
  }

  private run(call: Observable<Listing>, notice: string): void {
    if (this.busy()) {
      return;
    }
    const price = String(this.form.controls.price.value ?? '').trim();
    this.priceError.set(
      price && Number(price) > 0 ? null : this.translate.instant('establishments.request.required'),
    );
    if (this.priceError()) {
      return;
    }
    this.failure.set(null);
    this.notice.set(null);
    this.busy.set(true);
    call.subscribe({
      next: (saved) => {
        this.busy.set(false);
        this.fill(saved);
        this.notice.set(this.translate.instant(notice));
      },
      error: (error: unknown) => {
        this.fail(error);
        // La publication a pu échouer après l'enregistrement.
        const current = this.listing();
        if (current) {
          this.api.getListing(current.id).subscribe((listing) => this.listing.set(listing));
        }
      },
    });
  }

  private fill(listing: Listing): void {
    this.listing.set(listing);
    this.type.set(listing.type);
    const string = (value: number | undefined) => (value === undefined ? '' : String(value));
    const rental = listing.rental;
    const sale = listing.sale;
    this.form.controls.options.clear();
    rental?.options.forEach((option) =>
      this.form.controls.options.push(
        optionForm(option.name, String(option.price), option.pricingUnit),
      ),
    );
    this.form.controls.seasons.clear();
    rental?.seasons.forEach((season) =>
      this.form.controls.seasons.push(
        seasonForm(season.name ?? '', season.startsOn, season.endsOn, String(season.pricePerDay)),
      ),
    );
    this.form.patchValue({
      title: listing.pendingText
        ? (listing.pendingTitle ?? '')
        : listing.titleCustom
          ? listing.title
          : '',
      description: (listing.pendingText ? listing.pendingDescription : listing.description) ?? '',
      price: string(rental?.pricePerDay ?? sale?.price),
      pricePerWeek: string(rental?.pricePerWeek),
      pricePerMonth: string(rental?.pricePerMonth),
      chauffeurPrice: string(rental?.chauffeurPricePerDay),
      deposit: string(rental ? rental.deposit : sale?.depositAmount),
      minDays: string(rental?.minDays),
      maxDays: string(rental?.maxDays),
      negotiable: sale?.negotiable ?? false,
      condition: sale?.condition ?? '',
      warrantyMonths: string(sale?.warrantyMonths),
      history: sale?.maintenanceHistory ?? '',
    });
  }

  private fail(error: unknown): void {
    this.busy.set(false);
    this.failure.set(errorMessage(this.translate, problemCode(error)));
  }
}
