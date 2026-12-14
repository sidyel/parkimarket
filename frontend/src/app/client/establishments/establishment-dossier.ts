import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { Title } from '@angular/platform-browser';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { Observable } from 'rxjs';
import { Establishment, EstablishmentDocument, MyEstablishmentsService } from '../../api';
import { errorMessage } from '../../core/errors/error-message';
import { problemCode } from '../../core/errors/problem';
import { Button } from '../../shared/ui/button/button';

const DOCUMENT_TYPES = ['NINEA', 'RCCM', 'CNI_GERANT', 'AUTRE'] as const;
type DocumentType = (typeof DOCUMENT_TYPES)[number];

/** F-PRO-01 : pièces (privées) et photos d'un établissement. */
@Component({
  selector: 'pm-establishment-dossier',
  imports: [Button, RouterLink, TranslatePipe],
  templateUrl: './establishment-dossier.html',
  styleUrl: './establishments.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class EstablishmentDossier {
  private readonly api = inject(MyEstablishmentsService);
  private readonly translate = inject(TranslateService);
  private readonly id = inject(ActivatedRoute).snapshot.paramMap.get('id')!;

  protected readonly item = signal<Establishment | null>(null);
  protected readonly failure = signal<string | null>(null);
  protected readonly busy = signal(false);

  protected readonly rows = computed(() => {
    const documents = this.item()?.documents ?? [];
    return DOCUMENT_TYPES.map((type) => ({
      type,
      documents: documents.filter((document) => document.type === type),
    }));
  });
  protected readonly editable = computed(() => {
    const status = this.item()?.status;
    return status === 'EN_ATTENTE_VALIDATION' || status === 'REFUSE';
  });

  constructor() {
    inject(Title).setTitle(this.translate.instant('establishments.dossier.metaTitle'));
    this.load();
  }

  protected addDocument(type: DocumentType, input: HTMLInputElement): void {
    const file = this.take(input);
    if (file) {
      this.run(this.api.uploadEstablishmentDocument(this.id, type, file));
    }
  }

  protected addPhoto(input: HTMLInputElement): void {
    const file = this.take(input);
    if (file) {
      this.run(this.api.uploadEstablishmentPhoto(this.id, file));
    }
  }

  protected removePhoto(photoId: string): void {
    this.run(this.api.deleteEstablishmentPhoto(this.id, photoId));
  }

  /** Le document passe par l'API, avec le jeton : il n'a pas d'adresse à ouvrir directement. */
  protected open(document: EstablishmentDocument): void {
    this.failure.set(null);
    // Ouverte pendant le clic, sinon le navigateur bloque la nouvelle fenêtre.
    const tab = window.open('', '_blank');
    this.api.downloadMyDocument(this.id, document.id).subscribe({
      next: (content) => {
        const url = URL.createObjectURL(content);
        if (tab) {
          tab.location.href = url;
        } else {
          window.location.assign(url);
        }
        setTimeout(() => URL.revokeObjectURL(url), 60_000);
      },
      error: (error: unknown) => {
        tab?.close();
        this.fail(error);
      },
    });
  }

  private take(input: HTMLInputElement): File | undefined {
    const file = input.files?.[0];
    input.value = '';
    return file;
  }

  private run(call: Observable<unknown>): void {
    this.failure.set(null);
    this.busy.set(true);
    call.subscribe({
      next: () => {
        this.busy.set(false);
        this.load();
      },
      error: (error: unknown) => this.fail(error),
    });
  }

  private load(): void {
    this.api.getMyEstablishment(this.id).subscribe({
      next: (item) => this.item.set(item),
      error: (error: unknown) => this.fail(error),
    });
  }

  private fail(error: unknown): void {
    this.busy.set(false);
    this.failure.set(errorMessage(this.translate, problemCode(error)));
  }
}
