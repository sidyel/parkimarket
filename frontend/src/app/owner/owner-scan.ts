import { ChangeDetectionStrategy, Component, OnDestroy, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Title } from '@angular/platform-browser';
import { Router } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { Observable } from 'rxjs';
import {
  OwnerCounterService,
  OwnerSpotAccessService,
  ScanResult,
  SpotBooking,
  SpotScanResult,
} from '../api';
import { errorMessage } from '../core/errors/error-message';
import { problemCode } from '../core/errors/problem';
import { Button } from '../shared/ui/button/button';
import { OwnerContext } from './owner-context';

interface Detector {
  detect(source: HTMLVideoElement): Promise<{ rawValue: string }[]>;
}

/**
 * F-PRO-36 : scan du QR code d'un client. L'appareil photo est utilisé quand le navigateur sait lire un QR code ; sinon
 * (ou en plus) le code se saisit à la main. Un code valable ouvre la remise du véhicule.
 */
@Component({
  selector: 'pm-owner-scan',
  imports: [Button, FormsModule, TranslatePipe],
  template: `
    <section class="ov" aria-labelledby="scan-title">
      <h1 id="scan-title" class="heading-1">{{ 'scan.title' | translate }}</h1>
      <p class="ov__muted">{{ 'scan.intro' | translate }}</p>

      @if (camera()) {
        <video #video class="ov__video" playsinline muted data-video></video>
      } @else if (supported) {
        <button pmButton variant="secondary" type="button" data-start-camera (click)="start()">
          {{ 'scan.camera' | translate }}
        </button>
      }

      <form class="ov__card ov__form" (ngSubmit)="submit(code)" data-scan-form>
        <label class="ov__field">
          <span>{{ 'scan.code' | translate }}</span>
          <input class="pm-input" name="code" autocomplete="off" data-code [(ngModel)]="code" />
        </label>
        @if (error(); as message) {
          <p class="ov__error" role="alert">{{ message }}</p>
        }
        <div class="ov__row">
          <button pmButton variant="primary" type="submit" [disabled]="busy() || !code.trim()">
            {{ 'scan.open' | translate }}
          </button>
        </div>
      </form>

      <form class="ov__card ov__form" (ngSubmit)="byPlate()" data-plate-form>
        <label class="ov__field">
          <span>{{ 'scan.plate' | translate }}</span>
          <input class="pm-input" name="plate" autocomplete="off" data-plate [(ngModel)]="plate" />
        </label>
        <div class="ov__row">
          <button
            pmButton
            variant="secondary"
            type="submit"
            [disabled]="!plate.trim()"
            data-plate-search
          >
            {{ 'scan.findPlate' | translate }}
          </button>
        </div>
      </form>

      @for (found of spotResults(); track found.booking.id) {
        <div class="ov__card" data-spot-found>
          <strong>{{ found.booking.spotNumber }} · {{ found.booking.plateNumber }}</strong>
          <span class="ov__muted">{{ found.booking.reference }}</span>
          @if (found.action === 'ENTRY') {
            <button
              pmButton
              variant="primary"
              type="button"
              data-spot-entry
              (click)="enter(found.booking)"
            >
              {{ 'scan.entry' | translate }}
            </button>
          } @else if (found.action === 'EXIT') {
            <button
              pmButton
              variant="primary"
              type="button"
              data-spot-exit
              (click)="leave(found.booking)"
            >
              {{ 'scan.exit' | translate }}
            </button>
          } @else {
            <span class="ov__muted">{{ 'scan.noAction' | translate }}</span>
          }
          @if (found.booking.overstayAmount > 0) {
            <span data-spot-overstay>{{
              'scan.overstay' | translate: { hours: found.booking.overstayHours }
            }}</span>
          }
        </div>
      }
    </section>
  `,
  styleUrl: './owner-overview.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class OwnerScan implements OnDestroy {
  private readonly api = inject(OwnerCounterService);
  private readonly spots = inject(OwnerSpotAccessService);
  private readonly context = inject(OwnerContext);
  private readonly router = inject(Router);
  private readonly translate = inject(TranslateService);

  protected readonly supported =
    typeof window !== 'undefined' && 'BarcodeDetector' in window && !!navigator.mediaDevices;
  protected readonly camera = signal(false);
  protected readonly busy = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly spotResults = signal<SpotScanResult[]>([]);
  protected code = '';
  protected plate = '';
  private stream: MediaStream | null = null;
  private stopped = false;

  constructor() {
    inject(Title).setTitle(this.translate.instant('scan.metaTitle'));
  }

  ngOnDestroy(): void {
    this.stopped = true;
    this.stream?.getTracks().forEach((track) => track.stop());
  }

  protected async start(): Promise<void> {
    try {
      this.stream = await navigator.mediaDevices.getUserMedia({
        video: { facingMode: 'environment' },
      });
      this.camera.set(true);
      const video = await this.waitForVideo();
      video.srcObject = this.stream;
      await video.play();
      const Detector = (window as unknown as { BarcodeDetector: new (o: object) => Detector })
        .BarcodeDetector;
      const detector = new Detector({ formats: ['qr_code'] });
      const loop = async (): Promise<void> => {
        if (this.stopped || this.busy()) {
          return;
        }
        const found = await detector.detect(video).catch(() => []);
        if (found.length) {
          this.submit(found[0].rawValue);
          return;
        }
        setTimeout(() => void loop(), 400);
      };
      void loop();
    } catch {
      this.camera.set(false);
      this.error.set(this.translate.instant('scan.noCamera'));
    }
  }

  private async waitForVideo(): Promise<HTMLVideoElement> {
    for (let i = 0; i < 20; i++) {
      const video = document.querySelector<HTMLVideoElement>('[data-video]');
      if (video) {
        return video;
      }
      await new Promise((resolve) => setTimeout(resolve, 50));
    }
    throw new Error('video');
  }

  protected submit(code: string): void {
    const parking = this.context.selectedId();
    if (!parking || !code.trim() || this.busy()) {
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    this.spotResults.set([]);
    if (code.trim().startsWith('PKP-')) {
      // QR code d'une place de parking (F-PRO-53) : entrée ou sortie, pas de remise de véhicule.
      this.spots.scanSpotQr(parking, { code: code.trim() }).subscribe({
        next: (found) => {
          this.busy.set(false);
          this.spotResults.set([found]);
        },
        error: (failure: unknown) => {
          this.busy.set(false);
          this.error.set(errorMessage(this.translate, problemCode(failure)));
        },
      });
      return;
    }
    this.api.scanReservationQr(parking, { code: code.trim() }).subscribe({
      next: (found) => {
        this.busy.set(false);
        this.open(found);
      },
      error: (failure: unknown) => {
        this.busy.set(false);
        this.error.set(errorMessage(this.translate, problemCode(failure)));
        if (this.camera()) {
          setTimeout(() => void this.start(), 1500);
        }
      },
    });
  }

  /** F-PRO-53 : le véhicule est cherché par son immatriculation. */
  protected byPlate(): void {
    const parking = this.context.selectedId();
    if (!parking || !this.plate.trim()) {
      return;
    }
    this.error.set(null);
    this.spots.findSpotBookingsByPlate(parking, this.plate.trim()).subscribe({
      next: (list) => {
        this.spotResults.set(list);
        if (list.length === 0) {
          this.error.set(this.translate.instant('scan.noPlate'));
        }
      },
      error: (failure: unknown) =>
        this.error.set(errorMessage(this.translate, problemCode(failure))),
    });
  }

  protected enter(booking: SpotBooking): void {
    this.act(this.spots.enterSpot(booking.id));
  }

  protected leave(booking: SpotBooking): void {
    this.act(this.spots.exitSpot(booking.id));
  }

  private act(call: Observable<SpotBooking>): void {
    this.error.set(null);
    call.subscribe({
      next: (updated) =>
        this.spotResults.set([
          { booking: updated, action: updated.status === 'EN_COURS' ? 'EXIT' : 'NONE' },
        ]),
      error: (failure: unknown) =>
        this.error.set(errorMessage(this.translate, problemCode(failure))),
    });
  }

  /** Une réservation confirmée ouvre la remise du véhicule ; les autres, la liste filtrée sur leur référence. */
  private open(found: ScanResult): void {
    if (found.status === 'CONFIRMEE') {
      void this.router.navigate(['/espace/reservations', found.reservationId, 'remise']);
    } else {
      void this.router.navigate(['/espace/reservations'], {
        queryParams: { reference: found.reference },
      });
    }
  }
}
