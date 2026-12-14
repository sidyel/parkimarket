import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule } from '@angular/forms';
import { Title } from '@angular/platform-browser';
import { Router, RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import {
  EstablishmentInputTypeEnum,
  MyEstablishmentsService,
  ReferentialItem,
  ReferentialsService,
} from '../../api';
import { errorMessage } from '../../core/errors/error-message';
import { problemCode } from '../../core/errors/problem';
import { Button } from '../../shared/ui/button/button';
import { Field } from '../../shared/ui/field/field';
import { FieldControl } from '../../shared/ui/field/field-control';

const REQUIRED = ['name', 'ninea', 'rccm', 'phone', 'cityId', 'address'] as const;
type Required = (typeof REQUIRED)[number];

/** F-PRO-01 : demande d'ouverture d'un établissement. Les pièces se déposent ensuite. */
@Component({
  selector: 'pm-establishment-request',
  imports: [Button, Field, FieldControl, ReactiveFormsModule, RouterLink, TranslatePipe],
  templateUrl: './establishment-request.html',
  styleUrl: './establishments.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class EstablishmentRequest {
  private readonly api = inject(MyEstablishmentsService);
  private readonly referentials = inject(ReferentialsService);
  private readonly router = inject(Router);
  private readonly translate = inject(TranslateService);

  // Les vendeurs internationaux s'inscrivent au lot 8.
  protected readonly types = ['PARKING', 'CONCESSION', 'AGENCE_LOCATION'];
  protected readonly cities = signal<readonly ReferentialItem[]>([]);
  protected readonly districts = signal<readonly ReferentialItem[]>([]);
  protected readonly errors = signal<Partial<Record<Required, string>>>({});
  protected readonly failure = signal<string | null>(null);
  protected readonly busy = signal(false);
  protected readonly position = signal<{ latitude: number; longitude: number } | null>(null);
  protected readonly positionFailed = signal(false);

  protected readonly form = new FormGroup({
    type: new FormControl('PARKING', { nonNullable: true }),
    name: new FormControl('', { nonNullable: true }),
    ninea: new FormControl('', { nonNullable: true }),
    rccm: new FormControl('', { nonNullable: true }),
    phone: new FormControl('', { nonNullable: true }),
    cityId: new FormControl('', { nonNullable: true }),
    districtId: new FormControl('', { nonNullable: true }),
    address: new FormControl('', { nonNullable: true }),
    description: new FormControl('', { nonNullable: true }),
  });

  constructor() {
    inject(Title).setTitle(this.translate.instant('establishments.request.metaTitle'));
    this.referentials.listReferential('cities').subscribe((list) => this.cities.set(list));
  }

  protected chooseCity(cityId: string): void {
    this.form.controls.districtId.setValue('');
    this.districts.set([]);
    if (cityId) {
      this.referentials
        .listReferential('districts', cityId)
        .subscribe((list) => this.districts.set(list));
    }
  }

  /** Coordonnées GPS de l'appareil, si la personne est sur place. */
  protected locate(): void {
    this.positionFailed.set(false);
    if (!navigator.geolocation) {
      this.positionFailed.set(true);
      return;
    }
    navigator.geolocation.getCurrentPosition(
      ({ coords }) =>
        this.position.set({
          latitude: Number(coords.latitude.toFixed(6)),
          longitude: Number(coords.longitude.toFixed(6)),
        }),
      () => this.positionFailed.set(true),
    );
  }

  protected submit(): void {
    const value = this.form.getRawValue();
    const errors: Partial<Record<Required, string>> = {};
    for (const name of REQUIRED) {
      if (!value[name].trim()) {
        errors[name] = this.translate.instant('establishments.request.required');
      }
    }
    this.errors.set(errors);
    this.failure.set(null);
    if (Object.keys(errors).length || this.busy()) {
      return;
    }
    this.busy.set(true);
    this.api
      .requestEstablishment({
        ...value,
        type: value.type as EstablishmentInputTypeEnum,
        districtId: value.districtId || undefined,
        description: value.description || undefined,
        ...this.position(),
      })
      .subscribe({
        next: (created) => void this.router.navigate(['/mes-etablissements', created.id]),
        error: (error: unknown) => {
          this.busy.set(false);
          this.failure.set(errorMessage(this.translate, problemCode(error)));
        },
      });
  }
}
