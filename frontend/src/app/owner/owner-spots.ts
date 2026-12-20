import { isPlatformBrowser } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  PLATFORM_ID,
  effect,
  inject,
  signal,
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Title } from '@angular/platform-browser';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import {
  OccupancyCell,
  OwnerSpotsService,
  SpotInput,
  SpotInputSizeEnum,
  SpotInputTypeEnum,
  StatusInputStatusEnum,
} from '../api';
import { errorMessage } from '../core/errors/error-message';
import { problemCode } from '../core/errors/problem';
import { Button } from '../shared/ui/button/button';
import { OwnerContext } from './owner-context';

/** Le plan d'occupation se rafraîchit seul (F-PRO-52, 5.9). */
export const OCCUPANCY_REFRESH_MS = 30_000;

/**
 * F-PRO-50 à 52 : les places de l'établissement, leurs tarifs et leur occupation du moment. Seuls le numéro, le type,
 * la taille et un tarif sont obligatoires ; la zone est « Principale » par défaut.
 */
@Component({
  selector: 'pm-owner-spots',
  imports: [Button, FormsModule, TranslatePipe],
  templateUrl: './owner-spots.html',
  styleUrl: './owner-spots.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class OwnerSpots {
  private readonly api = inject(OwnerSpotsService);
  private readonly context = inject(OwnerContext);
  private readonly translate = inject(TranslateService);

  protected readonly cells = signal<OccupancyCell[] | null>(null);
  protected readonly types = Object.values(SpotInputTypeEnum);
  protected readonly sizes = Object.values(SpotInputSizeEnum);
  protected readonly error = signal<string | null>(null);

  protected number = '';
  protected type: SpotInputTypeEnum = SpotInputTypeEnum.Couverte;
  protected size: SpotInputSizeEnum = SpotInputSizeEnum.Voiture;
  protected perHour = '';
  protected perDay = '';
  protected perMonth = '';
  protected zone = '';

  constructor() {
    inject(Title).setTitle(this.translate.instant('spots.metaTitle'));
    effect(() => {
      if (this.context.selectedId()) {
        this.refresh();
      }
    });
    if (isPlatformBrowser(inject(PLATFORM_ID))) {
      const timer = setInterval(() => this.refresh(), OCCUPANCY_REFRESH_MS);
      inject(DestroyRef).onDestroy(() => clearInterval(timer));
    }
  }

  protected refresh(): void {
    const parking = this.context.selectedId();
    if (!parking) {
      return;
    }
    this.api.getSpotOccupancy(parking).subscribe({
      next: (list) => this.cells.set(list),
      error: (failure) => this.error.set(errorMessage(this.translate, problemCode(failure))),
    });
  }

  protected add(): void {
    const parking = this.context.selectedId();
    if (!parking) {
      return;
    }
    this.error.set(null);
    const input: SpotInput = {
      number: this.number,
      type: this.type,
      size: this.size,
      pricePerHour: this.amount(this.perHour),
      pricePerDay: this.amount(this.perDay),
      pricePerMonth: this.amount(this.perMonth),
    };
    this.zoneThen(parking, (zoneId) =>
      this.api.createSpot(parking, { ...input, zoneId }).subscribe({
        next: () => {
          this.number = '';
          this.perHour = this.perDay = this.perMonth = '';
          this.refresh();
        },
        error: (failure) => this.error.set(errorMessage(this.translate, problemCode(failure))),
      }),
    );
  }

  protected toggle(cell: OccupancyCell): void {
    const status =
      cell.state === 'HORS_SERVICE'
        ? StatusInputStatusEnum.Disponible
        : StatusInputStatusEnum.HorsService;
    this.api.changeSpotStatus(cell.id, { status }).subscribe({
      next: () => this.refresh(),
      error: (failure) => this.error.set(errorMessage(this.translate, problemCode(failure))),
    });
  }

  protected remove(cell: OccupancyCell): void {
    this.api.deleteSpot(cell.id).subscribe({
      next: () => this.refresh(),
      error: (failure) => this.error.set(errorMessage(this.translate, problemCode(failure))),
    });
  }

  /** Une zone saisie est créée au besoin ; sinon le serveur choisit « Principale ». */
  private zoneThen(parking: string, next: (zoneId: string | undefined) => void): void {
    const name = this.zone.trim();
    if (!name) {
      next(undefined);
      return;
    }
    this.api.listSpotZones(parking).subscribe({
      next: (zones) => {
        const known = zones.find((candidate) => candidate.name === name);
        if (known) {
          next(known.id);
          return;
        }
        this.api.createSpotZone(parking, { name }).subscribe({
          next: (created) => next(created.id),
          error: (failure) => this.error.set(errorMessage(this.translate, problemCode(failure))),
        });
      },
      error: (failure) => this.error.set(errorMessage(this.translate, problemCode(failure))),
    });
  }

  private amount(value: string): number | undefined {
    const parsed = Number.parseInt(value, 10);
    return Number.isFinite(parsed) && parsed > 0 ? parsed : undefined;
  }
}
