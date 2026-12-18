import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule } from '@angular/forms';
import { Title } from '@angular/platform-browser';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { concat, from, Observable, switchMap, toArray } from 'rxjs';
import {
  Listing,
  OwnerListingsService,
  OwnerSoldElsewhereService,
  OwnerVehiclesService,
  ReferentialItem,
  ReferentialsService,
  Vehicle,
  VehicleDocument,
  VehicleInput,
  VehicleInputFuelEnum,
  VehicleInputGearboxEnum,
} from '../api';
import { errorMessage } from '../core/errors/error-message';
import { problemCode } from '../core/errors/problem';
import { openBlob } from '../shared/files/open-blob';
import { reduceImage } from '../shared/files/reduce-image';
import { Button } from '../shared/ui/button/button';
import { Field } from '../shared/ui/field/field';
import { FieldControl } from '../shared/ui/field/field-control';
import { OwnerContext } from './owner-context';

const DOCUMENTS = ['CARTE_GRISE', 'ASSURANCE', 'VISITE_TECHNIQUE'] as const;
type DocumentType = (typeof DOCUMENTS)[number];
type Step = 'vehicle' | 'photos' | 'details';
type Invalid = 'modelId' | 'brandName' | 'modelName' | 'plateNumber' | 'vin';

const text = () => new FormControl('', { nonNullable: true });
const flag = () => new FormControl(false, { nonNullable: true });

/** F-PRO-10, 11, 12 : saisie d'un véhicule en trois petites étapes. */
@Component({
  selector: 'pm-vehicle-editor',
  imports: [Button, Field, FieldControl, ReactiveFormsModule, RouterLink, TranslatePipe],
  templateUrl: './vehicle-editor.html',
  styleUrls: ['../client/establishments/establishments.scss', './vehicle-editor.scss'],
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class VehicleEditor {
  private readonly api = inject(OwnerVehiclesService);
  private readonly referentials = inject(ReferentialsService);
  private readonly listingsApi = inject(OwnerListingsService);
  private readonly soldApi = inject(OwnerSoldElsewhereService);
  private readonly translate = inject(TranslateService);
  private readonly router = inject(Router);
  private readonly context = inject(OwnerContext);
  private readonly route = inject(ActivatedRoute);

  private readonly editing = inject(ActivatedRoute).snapshot.paramMap.has('id');
  protected readonly steps: readonly Step[] = ['vehicle', 'photos', 'details'];
  protected readonly documentTypes = DOCUMENTS;
  protected readonly fuels = Object.values(VehicleInputFuelEnum);
  protected readonly gearboxes = Object.values(VehicleInputGearboxEnum);
  protected readonly step = signal<Step>('vehicle');
  protected readonly vehicle = signal<Vehicle | null>(null);
  protected readonly listingTypes = ['LOCATION', 'VENTE'] as const;
  protected readonly listings = signal<readonly Listing[]>([]);
  protected readonly brands = signal<readonly ReferentialItem[]>([]);
  protected readonly models = signal<readonly ReferentialItem[]>([]);
  protected readonly categories = signal<readonly ReferentialItem[]>([]);
  protected readonly equipments = signal<readonly ReferentialItem[]>([]);
  protected readonly equipmentIds = signal<ReadonlySet<string>>(new Set());
  protected readonly errors = signal<Partial<Record<Invalid | DocumentType, string>>>({});
  protected readonly failure = signal<string | null>(null);
  protected readonly notice = signal<string | null>(null);
  protected readonly busy = signal(false);
  protected readonly soldAsking = signal(false);
  protected readonly soldNote = signal('');
  protected readonly sold = signal<'reviewed' | 'done' | null>(null);
  protected readonly isNew = computed(() => !this.vehicle());
  /** Tant que le véhicule n'est pas arrivé, pas de formulaire : la saisie serait écrasée. */
  protected readonly loading = computed(() => this.editing && !this.vehicle());

  protected readonly form = new FormGroup({
    brandId: text(),
    modelId: text(),
    notListed: flag(),
    brandName: text(),
    modelName: text(),
    plateNumber: text(),
    unregistered: flag(),
    vin: text(),
    year: text(),
    fuel: text(),
    gearbox: text(),
    categoryId: text(),
    trimLevel: text(),
    seats: text(),
    doors: text(),
    mileage: text(),
    color: text(),
    airConditioning: flag(),
  });
  protected readonly expiry = new FormGroup({
    CARTE_GRISE: text(),
    ASSURANCE: text(),
    VISITE_TECHNIQUE: text(),
  });

  constructor() {
    inject(Title).setTitle(this.translate.instant('vehicles.metaTitle'));
    this.list('brands').subscribe((list) => this.brands.set(list));
    this.list('categories').subscribe((list) => this.categories.set(list));
    this.list('equipments').subscribe((list) => this.equipments.set(list));
    const id = this.route.snapshot.paramMap.get('id');
    if (id) {
      const wanted = this.route.snapshot.queryParamMap.get('etape');
      this.step.set(this.steps.find((step) => step === wanted) ?? 'vehicle');
      this.api.getVehicle(id).subscribe({
        next: (vehicle) => {
          this.fill(vehicle);
          this.listingsApi
            .listListings(vehicle.parkingId)
            .subscribe((list) =>
              this.listings.set(list.filter((listing) => listing.vehicleId === vehicle.id)),
            );
        },
        error: (error: unknown) => this.fail(error),
      });
    }
  }

  protected chooseBrand(brandId: string): void {
    this.form.controls.modelId.setValue('');
    this.loadModels(brandId);
  }

  /** Catégorie et places suivent le modèle choisi ; elles restent modifiables. */
  protected chooseModel(modelId: string): void {
    const model = this.models().find((item) => item.id === modelId);
    this.form.controls.categoryId.setValue(model?.categoryId ?? '');
    this.form.controls.seats.setValue(model?.seats ? String(model.seats) : '');
  }

  protected toggleEquipment(id: string, checked: boolean): void {
    const next = new Set(this.equipmentIds());
    if (checked) {
      next.add(id);
    } else {
      next.delete(id);
    }
    this.equipmentIds.set(next);
  }

  /** Crée le véhicule à la première étape, l'enregistre ensuite. */
  protected save(): void {
    if (this.busy() || !this.validate()) {
      return;
    }
    const vehicle = this.vehicle();
    const parkingId = this.context.selectedId();
    if (vehicle) {
      this.run(this.api.updateVehicle(vehicle.id, this.input()), 'vehicles.saved');
    } else if (parkingId) {
      this.start();
      this.api.createVehicle(parkingId, this.input()).subscribe({
        next: (created) => {
          this.busy.set(false);
          void this.router.navigate(['/espace/vehicules', created.id], {
            queryParams: { etape: 'photos' },
          });
        },
        error: (error: unknown) => this.fail(error),
      });
    }
  }

  protected addPhotos(input: HTMLInputElement): void {
    const files = Array.from(input.files ?? []);
    input.value = '';
    const id = this.vehicle()?.id;
    if (!id || !files.length) {
      return;
    }
    // L'une après l'autre : l'ordre choisi est conservé.
    const uploads = files.map((file) =>
      from(reduceImage(file)).pipe(switchMap((photo) => this.api.uploadVehiclePhoto(id, photo))),
    );
    this.run(concat(...uploads).pipe(toArray()), 'vehicles.photosSaved', false);
  }

  protected makeMain(photoId: string): void {
    const vehicle = this.vehicle()!;
    const others = vehicle.photos.map((photo) => photo.id).filter((id) => id !== photoId);
    this.run(
      this.api.orderVehiclePhotos(vehicle.id, { photoIds: [photoId, ...others] }),
      'vehicles.photosSaved',
      false,
    );
  }

  protected removePhoto(photoId: string): void {
    this.run(
      this.api.deleteVehiclePhoto(this.vehicle()!.id, photoId),
      'vehicles.photoRemoved',
      false,
    );
  }

  protected listingOf(type: string): Listing | undefined {
    return this.listings().find((listing) => listing.type === type);
  }

  protected document(type: DocumentType): VehicleDocument | undefined {
    return this.vehicle()?.documents.find((document) => document.type === type);
  }

  /** La date d'expiration se saisit avant de choisir le fichier (F-PRO-12). */
  protected pick(type: DocumentType, picker: HTMLInputElement): void {
    if (type !== 'CARTE_GRISE' && !this.expiry.controls[type].value) {
      this.errors.set({ [type]: this.translate.instant('vehicles.documents.expiryMissing') });
      return;
    }
    this.errors.set({});
    picker.click();
  }

  protected addDocument(type: DocumentType, input: HTMLInputElement): void {
    const file = input.files?.[0];
    input.value = '';
    const id = this.vehicle()?.id;
    if (!file || !id) {
      return;
    }
    const expiresAt = this.expiry.controls[type].value || undefined;
    const content = file.type.startsWith('image/') ? from(reduceImage(file)) : from([file]);
    this.run(
      content.pipe(
        switchMap((ready) => this.api.uploadVehicleDocument(id, type, ready, expiresAt)),
      ),
      'vehicles.documentSaved',
      false,
    );
  }

  protected open(document: VehicleDocument): void {
    this.failure.set(null);
    openBlob(this.api.downloadMyVehicleDocument(this.vehicle()!.id, document.id), (error) =>
      this.fail(error),
    );
  }

  /** F-PRO-43 : le véhicule a été vendu hors de la plateforme ; les annonces se ferment, sans commission. */
  protected declareSold(): void {
    if (this.busy()) {
      return;
    }
    this.busy.set(true);
    this.failure.set(null);
    this.soldApi
      .declareSoldElsewhere(this.vehicle()!.id, { note: this.soldNote().trim() || undefined })
      .subscribe({
        next: (result) => {
          this.busy.set(false);
          this.soldAsking.set(false);
          this.sold.set(result.reviewed ? 'reviewed' : 'done');
          const current = this.vehicle()!;
          this.listingsApi
            .listListings(current.parkingId)
            .subscribe((list) =>
              this.listings.set(list.filter((listing) => listing.vehicleId === current.id)),
            );
        },
        error: (error: unknown) => this.fail(error),
      });
  }

  protected removeDocument(document: VehicleDocument): void {
    this.run(
      this.api.deleteVehicleDocument(this.vehicle()!.id, document.id),
      'vehicles.documentRemoved',
      false,
    );
  }

  private validate(): boolean {
    const value = this.form.getRawValue();
    const needed: Invalid[] = value.notListed ? ['brandName', 'modelName'] : ['modelId'];
    needed.push(value.unregistered ? 'vin' : 'plateNumber');
    const errors: Partial<Record<Invalid, string>> = {};
    for (const name of needed) {
      if (!value[name].trim()) {
        errors[name] = this.translate.instant('establishments.request.required');
      }
    }
    this.errors.set(errors);
    if (Object.keys(errors).length) {
      this.step.set('vehicle');
      return false;
    }
    return true;
  }

  private input(): VehicleInput {
    const value = this.form.getRawValue();
    // Un champ numérique renvoie un nombre, ou null une fois vidé.
    const number = (entry: unknown) =>
      entry === null || String(entry).trim() === '' ? undefined : Number(entry);
    return {
      modelId: value.notListed ? undefined : value.modelId,
      brandName: value.notListed ? value.brandName : undefined,
      modelName: value.notListed ? value.modelName : undefined,
      plateNumber: value.unregistered ? undefined : value.plateNumber,
      unregistered: value.unregistered,
      vin: value.vin || undefined,
      year: number(value.year),
      fuel: (value.fuel || undefined) as VehicleInputFuelEnum | undefined,
      gearbox: (value.gearbox || undefined) as VehicleInputGearboxEnum | undefined,
      categoryId: value.categoryId || undefined,
      trimLevel: value.trimLevel || undefined,
      seats: number(value.seats),
      doors: number(value.doors),
      mileage: number(value.mileage),
      color: value.color || undefined,
      airConditioning: value.airConditioning || undefined,
      equipmentIds: [...this.equipmentIds()],
    };
  }

  private fill(vehicle: Vehicle): void {
    this.vehicle.set(vehicle);
    const string = (value: number | undefined) => (value === undefined ? '' : String(value));
    this.equipmentIds.set(new Set(vehicle.equipmentIds));
    this.form.setValue({
      brandId: this.form.controls.brandId.value,
      modelId: vehicle.modelId ?? '',
      notListed: !vehicle.modelId,
      brandName: vehicle.modelId ? '' : vehicle.brandName,
      modelName: vehicle.modelId ? '' : vehicle.modelName,
      plateNumber: vehicle.plateNumber ?? '',
      unregistered: vehicle.unregistered,
      vin: vehicle.vin ?? '',
      year: string(vehicle.year),
      fuel: vehicle.fuel ?? '',
      gearbox: vehicle.gearbox ?? '',
      categoryId: vehicle.categoryId ?? '',
      trimLevel: vehicle.trimLevel ?? '',
      seats: string(vehicle.seats),
      doors: string(vehicle.doors),
      mileage: string(vehicle.mileage),
      color: vehicle.color ?? '',
      airConditioning: vehicle.airConditioning ?? false,
    });
    if (vehicle.modelId) {
      this.list('brands').subscribe((brands) => {
        const brand = brands.find((item) => item.name === vehicle.brandName);
        if (brand) {
          this.form.controls.brandId.setValue(brand.id);
          this.loadModels(brand.id);
        }
      });
    }
  }

  private list(type: string, parentId?: string): Observable<ReferentialItem[]> {
    return this.referentials.listReferential(type, parentId);
  }

  private loadModels(brandId: string): void {
    this.models.set([]);
    if (brandId) {
      this.list('models', brandId).subscribe((list) => this.models.set(list));
    }
  }

  private start(): void {
    this.failure.set(null);
    this.notice.set(null);
    this.busy.set(true);
  }

  /** @param refill faux pour les fichiers, afin de garder une saisie pas encore enregistrée */
  private run(call: Observable<unknown>, notice: string, refill = true): void {
    const id = this.vehicle()!.id;
    this.start();
    const reload = (succeeded: boolean) =>
      this.api.getVehicle(id).subscribe({
        next: (vehicle) => {
          this.busy.set(false);
          if (refill && succeeded) {
            this.fill(vehicle);
          } else {
            this.vehicle.set(vehicle);
          }
          if (succeeded) {
            this.notice.set(this.translate.instant(notice));
          }
        },
        error: (error: unknown) => this.fail(error),
      });
    call.subscribe({
      complete: () => reload(true),
      // Un envoi refusé peut suivre des envois réussis : on relit.
      error: (error: unknown) => {
        this.fail(error);
        reload(false);
      },
    });
  }

  private fail(error: unknown): void {
    this.busy.set(false);
    this.failure.set(errorMessage(this.translate, problemCode(error)));
  }
}
