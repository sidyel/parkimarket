import {
  ChangeDetectionStrategy,
  Component,
  effect,
  inject,
  signal,
  untracked,
  computed,
} from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule } from '@angular/forms';
import { Title } from '@angular/platform-browser';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { Observable } from 'rxjs';
import {
  Establishment,
  EstablishmentInputTypeEnum,
  OpeningDay,
  OwnerParkingsService,
  ProfileInputServicesEnum,
  ReferentialItem,
  ReferentialsService,
} from '../api';
import { errorMessage } from '../core/errors/error-message';
import { problemCode } from '../core/errors/problem';
import { Button } from '../shared/ui/button/button';
import { Field } from '../shared/ui/field/field';
import { FieldControl } from '../shared/ui/field/field-control';
import { OwnerContext } from './owner-context';
import { CloseEstablishment } from './close-establishment';
import { RentalPolicy } from './rental-policy';

const DAYS = [1, 2, 3, 4, 5, 6, 7];
const SERVICES = ['LAVAGE', 'GARDIENNAGE', 'LIVRAISON'] as const;
const REQUIRED = ['name', 'cityId'] as const;
type Required = (typeof REQUIRED)[number];
type Picture = 'logo' | 'banner';

/** Un jour sans horaire saisi reste « non renseigné » et n'est pas envoyé. */
function dayForm() {
  return new FormGroup({
    closed: new FormControl(false, { nonNullable: true }),
    allDay: new FormControl(false, { nonNullable: true }),
    opensAt: new FormControl('', { nonNullable: true }),
    closesAt: new FormControl('', { nonNullable: true }),
  });
}

/** F-PRO-02, F-PRO-03 : profil de l'établissement choisi. */
@Component({
  selector: 'pm-owner-space',
  imports: [
    Button,
    CloseEstablishment,
    Field,
    FieldControl,
    ReactiveFormsModule,
    RentalPolicy,
    TranslatePipe,
  ],
  templateUrl: './owner-space.html',
  styleUrls: ['../client/establishments/establishments.scss', './owner-space.scss'],
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class OwnerSpace {
  private readonly api = inject(OwnerParkingsService);
  private readonly referentials = inject(ReferentialsService);
  private readonly translate = inject(TranslateService);

  protected readonly days = DAYS;
  protected readonly serviceTypes = SERVICES;
  protected readonly pictures: readonly Picture[] = ['logo', 'banner'];
  private readonly context = inject(OwnerContext);
  protected readonly current = signal<Establishment | null>(null);
  protected readonly cities = signal<readonly ReferentialItem[]>([]);
  protected readonly districts = signal<readonly ReferentialItem[]>([]);
  protected readonly errors = signal<Partial<Record<Required, string>>>({});
  protected readonly failure = signal<string | null>(null);
  protected readonly notice = signal<string | null>(null);
  protected readonly busy = signal(false);

  protected readonly form = new FormGroup({
    name: new FormControl('', { nonNullable: true }),
    description: new FormControl('', { nonNullable: true }),
    ninea: new FormControl('', { nonNullable: true }),
    rccm: new FormControl('', { nonNullable: true }),
    phone: new FormControl('', { nonNullable: true }),
    cityId: new FormControl('', { nonNullable: true }),
    districtId: new FormControl('', { nonNullable: true }),
    address: new FormControl('', { nonNullable: true }),
    acceptsDirectPayment: new FormControl(false, { nonNullable: true }),
    services: new FormGroup({
      LAVAGE: new FormControl(false, { nonNullable: true }),
      GARDIENNAGE: new FormControl(false, { nonNullable: true }),
      LIVRAISON: new FormControl(false, { nonNullable: true }),
    }),
    hours: new FormGroup(Object.fromEntries(DAYS.map((day) => [day, dayForm()]))),
  });

  constructor() {
    inject(Title).setTitle(this.translate.instant('owner.metaTitle'));
    this.referentials.listReferential('cities').subscribe((list) => this.cities.set(list));
    // Le formulaire n'est rempli que quand on change d'établissement : une saisie en cours reste.
    const shown = computed(() => this.context.selectedId());
    effect(() => {
      const id = shown();
      if (id) {
        untracked(() => this.show(id));
      }
    });
  }

  private show(id: string): void {
    this.current.set(null);
    this.failure.set(null);
    this.notice.set(null);
    this.errors.set({});
    this.api.getOwnerParking(id).subscribe({
      next: (item) => {
        if (id === this.context.selectedId()) {
          this.current.set(item);
          this.fill(item);
        }
      },
      error: (error: unknown) => this.fail(error),
    });
  }

  protected chooseCity(cityId: string): void {
    this.form.controls.districtId.setValue('');
    this.loadDistricts(cityId);
  }

  /** Vrai si l'enregistrement retirera le badge (NINEA ou RCCM modifié). */
  protected losesBadge(): boolean {
    const item = this.current();
    const { ninea, rccm } = this.form.getRawValue();
    return (
      !!item?.verified && (ninea.trim() !== (item.ninea ?? '') || rccm.trim() !== (item.rccm ?? ''))
    );
  }

  protected save(): void {
    const item = this.current();
    const value = this.form.getRawValue();
    const errors: Partial<Record<Required, string>> = {};
    for (const name of REQUIRED) {
      if (!value[name].trim()) {
        errors[name] = this.translate.instant('establishments.request.required');
      }
    }
    this.errors.set(errors);
    if (!item || Object.keys(errors).length) {
      return;
    }
    const openingHours: OpeningDay[] = DAYS.flatMap((day) => {
      const { closed, allDay, opensAt, closesAt } = value.hours[day];
      if (!closed && !allDay && !opensAt && !closesAt) {
        return [];
      }
      return [
        closed || allDay ? { day, closed, allDay } : { day, closed, allDay, opensAt, closesAt },
      ];
    });
    this.run(
      this.api.updateOwnerParking(item.id, {
        information: {
          type: item.type as string as EstablishmentInputTypeEnum,
          name: value.name,
          description: value.description || undefined,
          ninea: value.ninea || undefined,
          rccm: value.rccm || undefined,
          phone: value.phone || undefined,
          address: value.address || undefined,
          cityId: value.cityId,
          districtId: value.districtId || undefined,
          latitude: item.latitude,
          longitude: item.longitude,
        },
        acceptsDirectPayment: value.acceptsDirectPayment,
        openingHours,
        services: SERVICES.filter((s) => value.services[s]) as ProfileInputServicesEnum[],
      }),
      'owner.saved',
    );
  }

  /** « Fermé » et « 24 h/24 » s'excluent. */
  protected exclude(day: number, checked: 'closed' | 'allDay'): void {
    const controls = this.form.controls.hours.controls[day].controls;
    if (controls[checked].value) {
      controls[checked === 'closed' ? 'allDay' : 'closed'].setValue(false);
    }
  }

  /** Vrai si ce jour n'a pas d'heures à saisir. */
  protected untimed(day: number): boolean {
    const { closed, allDay } = this.form.controls.hours.controls[day].getRawValue();
    return closed || allDay;
  }

  /** Évite de ressaisir les mêmes horaires jour par jour : ceux du lundi partout. */
  protected applyToAll(): void {
    const monday = this.form.controls.hours.controls[1].getRawValue();
    for (const day of DAYS.slice(1)) {
      this.form.controls.hours.controls[day].setValue(monday);
    }
  }

  protected upload(picture: Picture, input: HTMLInputElement): void {
    const file = input.files?.[0];
    input.value = '';
    const id = this.context.selectedId();
    if (!file || !id) {
      return;
    }
    this.run(
      picture === 'logo'
        ? this.api.uploadParkingLogo(id, file)
        : this.api.uploadParkingBanner(id, file),
      'owner.pictureSaved',
      false,
    );
  }

  protected remove(picture: Picture): void {
    const id = this.context.selectedId();
    if (id) {
      this.run(
        picture === 'logo' ? this.api.deleteParkingLogo(id) : this.api.deleteParkingBanner(id),
        'owner.pictureRemoved',
        false,
      );
    }
  }

  /** @param refill faux pour les images, afin de garder une saisie pas encore enregistrée */
  private run(call: Observable<unknown>, notice: string, refill = true): void {
    const id = this.context.selectedId();
    if (!id || this.busy()) {
      return;
    }
    this.failure.set(null);
    this.notice.set(null);
    this.busy.set(true);
    call.subscribe({
      next: () => {
        this.api.getOwnerParking(id).subscribe({
          next: (updated) => {
            this.busy.set(false);
            this.current.set(updated);
            this.context.update(updated);
            if (refill) {
              this.fill(updated);
            }
            this.notice.set(this.translate.instant(notice));
          },
          error: (error: unknown) => this.fail(error),
        });
      },
      error: (error: unknown) => this.fail(error),
    });
  }

  private fill(item: Establishment): void {
    this.loadDistricts(item.cityId);
    const hours = Object.fromEntries(
      DAYS.map((day) => {
        const saved = item.openingHours.find((entry) => entry.day === day);
        return [
          day,
          {
            closed: saved?.closed ?? false,
            allDay: saved?.allDay ?? false,
            opensAt: saved?.opensAt ?? '',
            closesAt: saved?.closesAt ?? '',
          },
        ];
      }),
    );
    const offered: readonly string[] = item.services;
    this.form.setValue({
      name: item.name,
      description: item.description ?? '',
      ninea: item.ninea ?? '',
      rccm: item.rccm ?? '',
      phone: item.phone,
      cityId: item.cityId,
      districtId: item.districtId ?? '',
      address: item.address ?? '',
      acceptsDirectPayment: item.acceptsDirectPayment,
      services: {
        LAVAGE: offered.includes('LAVAGE'),
        GARDIENNAGE: offered.includes('GARDIENNAGE'),
        LIVRAISON: offered.includes('LIVRAISON'),
      },
      hours,
    });
  }

  private loadDistricts(cityId: string): void {
    this.districts.set([]);
    if (cityId) {
      this.referentials
        .listReferential('districts', cityId)
        .subscribe((list) => this.districts.set(list));
    }
  }

  private fail(error: unknown): void {
    this.busy.set(false);
    this.failure.set(errorMessage(this.translate, problemCode(error)));
  }
}
