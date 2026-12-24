import {
  ChangeDetectionStrategy,
  Component,
  effect,
  inject,
  signal,
  untracked,
} from '@angular/core';
import { Title } from '@angular/platform-browser';
import { RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { Observable } from 'rxjs';
import { OwnerVehiclesService, StatusRequestStatusEnum, Vehicle } from '../api';
import { errorMessage } from '../core/errors/error-message';
import { problemCode } from '../core/errors/problem';
import { Button } from '../shared/ui/button/button';
import { OwnerContext } from './owner-context';
import { VehicleImport } from './vehicle-import';

const MANUAL = ['DISPONIBLE', 'INACTIF', 'VENDU'] as const;

/** F-PRO-10, F-PRO-14 : les véhicules de l'établissement choisi. */
@Component({
  selector: 'pm-owner-vehicles',
  imports: [Button, RouterLink, TranslatePipe, VehicleImport],
  templateUrl: './vehicles.html',
  styleUrls: ['../client/establishments/establishments.scss', './vehicles.scss'],
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class OwnerVehicles {
  private readonly api = inject(OwnerVehiclesService);
  private readonly translate = inject(TranslateService);
  protected readonly context = inject(OwnerContext);

  protected readonly manual = MANUAL;
  protected readonly vehicles = signal<readonly Vehicle[] | null>(null);
  protected readonly deleting = signal<string | null>(null);
  protected readonly failure = signal<string | null>(null);

  constructor() {
    inject(Title).setTitle(this.translate.instant('owner.metaTitle'));
    effect(() => {
      const id = this.context.selectedId();
      if (id) {
        untracked(() => this.load(id));
      }
    });
  }

  protected changeStatus(vehicle: Vehicle, status: string): void {
    this.run(
      this.api.changeVehicleStatus(vehicle.id, { status: status as StatusRequestStatusEnum }),
    );
  }

  protected delete(vehicle: Vehicle): void {
    this.deleting.set(null);
    this.run(this.api.deleteVehicle(vehicle.id));
  }

  /** La liste est relue dans tous les cas : un refus doit remettre l'ancien statut à l'écran. */
  private run(call: Observable<unknown>): void {
    const id = this.context.selectedId()!;
    this.failure.set(null);
    call.subscribe({
      next: () => this.load(id),
      error: (error: unknown) => {
        this.fail(error);
        this.load(id);
      },
    });
  }

  /** Après un import : la liste est relue. */
  protected reload(): void {
    const id = this.context.selectedId();
    if (id) {
      this.load(id);
    }
  }

  private load(parkingId: string): void {
    this.api.listVehicles(parkingId).subscribe({
      next: (list) => {
        if (parkingId === this.context.selectedId()) {
          this.vehicles.set(list);
        }
      },
      error: (error: unknown) => this.fail(error),
    });
  }

  private fail(error: unknown): void {
    this.failure.set(errorMessage(this.translate, problemCode(error)));
  }
}
