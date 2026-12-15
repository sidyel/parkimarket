import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule } from '@angular/forms';
import { Title } from '@angular/platform-browser';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { Observable } from 'rxjs';
import {
  AdminVehiclesService,
  ReferentialItem,
  ReferentialsService,
  Vehicle,
  VehicleDocument,
} from '../../api';
import { errorMessage } from '../../core/errors/error-message';
import { problemCode } from '../../core/errors/problem';
import { openBlob } from '../../shared/files/open-blob';
import { Button } from '../../shared/ui/button/button';
import { Field } from '../../shared/ui/field/field';
import { FieldControl } from '../../shared/ui/field/field-control';

const text = () => new FormControl('', { nonNullable: true });

/** F-ADM-02 : contrôle des documents et des modèles saisis librement. */
@Component({
  selector: 'pm-admin-vehicle',
  imports: [Button, DatePipe, Field, FieldControl, ReactiveFormsModule, RouterLink, TranslatePipe],
  templateUrl: './vehicle.html',
  styleUrl: '../users/users.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AdminVehicle {
  private readonly api = inject(AdminVehiclesService);
  private readonly referentials = inject(ReferentialsService);
  private readonly translate = inject(TranslateService);
  private readonly id = inject(ActivatedRoute).snapshot.paramMap.get('id')!;

  protected readonly vehicle = signal<Vehicle | null>(null);
  protected readonly brands = signal<readonly ReferentialItem[]>([]);
  protected readonly models = signal<readonly ReferentialItem[]>([]);
  protected readonly categories = signal<readonly ReferentialItem[]>([]);
  protected readonly failure = signal<string | null>(null);
  protected readonly busy = signal(false);
  protected readonly reason = text();
  protected readonly existing = new FormGroup({ brandId: text(), modelId: text() });
  protected readonly added = new FormGroup({
    brandName: text(),
    modelName: text(),
    categoryId: text(),
    seats: text(),
  });

  constructor() {
    inject(Title).setTitle(this.translate.instant('admin.vehicle.metaTitle'));
    this.referentials.listReferential('brands').subscribe((list) => this.brands.set(list));
    this.referentials.listReferential('categories').subscribe((list) => this.categories.set(list));
    this.api.getAdminVehicle(this.id).subscribe({
      next: (vehicle) => {
        this.vehicle.set(vehicle);
        this.added.patchValue({
          brandName: vehicle.brandName,
          modelName: vehicle.modelName,
          categoryId: vehicle.categoryId ?? '',
          seats: vehicle.seats ? String(vehicle.seats) : '',
        });
      },
      error: (error: unknown) => this.fail(error),
    });
  }

  protected chooseBrand(brandId: string): void {
    this.existing.controls.modelId.setValue('');
    this.models.set([]);
    if (brandId) {
      this.referentials
        .listReferential('models', brandId)
        .subscribe((list) => this.models.set(list));
    }
  }

  protected attach(): void {
    const { modelId } = this.existing.getRawValue();
    if (modelId) {
      this.run(this.api.attachVehicleModel(this.id, { modelId }));
    }
  }

  protected create(): void {
    const { brandName, modelName, categoryId, seats } = this.added.getRawValue();
    if (brandName.trim() && modelName.trim() && categoryId) {
      this.run(
        this.api.createVehicleModel(this.id, {
          brandName,
          modelName,
          categoryId,
          seats: seats ? Number(seats) : undefined,
        }),
      );
    }
  }

  protected open(document: VehicleDocument): void {
    this.failure.set(null);
    openBlob(this.api.downloadVehicleDocument(this.id, document.id), (error) => this.fail(error));
  }

  protected approve(document: VehicleDocument): void {
    this.run(this.api.approveVehicleDocument(this.id, document.id));
  }

  protected reject(document: VehicleDocument): void {
    const reason = this.reason.value.trim();
    if (!reason) {
      this.failure.set(this.translate.instant('admin.vehicle.reasonMissing'));
      return;
    }
    this.run(this.api.rejectVehicleDocument(this.id, document.id, { reason }));
  }

  private run(call: Observable<Vehicle>): void {
    if (this.busy()) {
      return;
    }
    this.failure.set(null);
    this.busy.set(true);
    call.subscribe({
      next: (vehicle) => {
        this.busy.set(false);
        this.reason.setValue('');
        this.vehicle.set(vehicle);
      },
      error: (error: unknown) => this.fail(error),
    });
  }

  private fail(error: unknown): void {
    this.busy.set(false);
    this.failure.set(errorMessage(this.translate, problemCode(error)));
  }
}
