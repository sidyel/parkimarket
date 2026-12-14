import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule } from '@angular/forms';
import { Title } from '@angular/platform-browser';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import {
  EstablishmentInputTypeEnum,
  MyEstablishmentsService,
  ReferentialItem,
  ReferentialsService,
} from '../../api';
import { AuthSession } from '../../core/auth/auth-session';
import { errorMessage } from '../../core/errors/error-message';
import { problemCode } from '../../core/errors/problem';
import { Button } from '../../shared/ui/button/button';
import { Field } from '../../shared/ui/field/field';
import { FieldControl } from '../../shared/ui/field/field-control';

const REQUIRED = ['name', 'cityId'] as const;
type Required = (typeof REQUIRED)[number];

/**
 * F-PRO-01 : demande d'ouverture d'un établissement, ou correction d'un dossier refusé. Les pièces se
 * déposent sur la fiche.
 */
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

  /** Établissement corrigé, ou {@code null} pour une nouvelle demande. */
  protected readonly id = inject(ActivatedRoute).snapshot.paramMap.get('id');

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
    this.form.controls.phone.setValue(inject(AuthSession).user()?.phone ?? '');
    if (this.id) {
      this.prefill(this.id);
    }
  }

  private prefill(id: string): void {
    this.api.getMyEstablishment(id).subscribe((item) => {
      this.chooseCity(item.cityId);
      this.form.setValue({
        type: item.type,
        name: item.name,
        ninea: item.ninea ?? '',
        rccm: item.rccm ?? '',
        phone: item.phone,
        cityId: item.cityId,
        districtId: item.districtId ?? '',
        address: item.address ?? '',
        description: item.description ?? '',
      });
      if (item.latitude != null && item.longitude != null) {
        this.position.set({ latitude: item.latitude, longitude: item.longitude });
      }
    });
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
    const input = {
      ...value,
      type: value.type as EstablishmentInputTypeEnum,
      phone: value.phone || undefined,
      address: value.address || undefined,
      ninea: value.ninea || undefined,
      rccm: value.rccm || undefined,
      districtId: value.districtId || undefined,
      description: value.description || undefined,
      ...this.position(),
    };
    const call = this.id
      ? this.api.correctEstablishment(this.id, input)
      : this.api.requestEstablishment(input);
    call.subscribe({
      next: (saved) => void this.router.navigate(['/mes-etablissements', saved.id]),
      error: (error: unknown) => {
        this.busy.set(false);
        this.failure.set(errorMessage(this.translate, problemCode(error)));
      },
    });
  }
}
