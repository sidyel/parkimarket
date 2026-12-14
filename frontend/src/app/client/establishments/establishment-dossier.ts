import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { Title } from '@angular/platform-browser';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { Observable } from 'rxjs';
import { Establishment, EstablishmentDocument, MyEstablishmentsService } from '../../api';
import { errorMessage } from '../../core/errors/error-message';
import { problemCode } from '../../core/errors/problem';
import { openBlob } from '../../shared/files/open-blob';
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
  /** Après validation, le NINEA, le RCCM et la pièce du gérant se remplacent encore. */
  protected editable(type: DocumentType): boolean {
    const status = this.item()?.status;
    return (
      status === 'EN_ATTENTE_VALIDATION' ||
      status === 'REFUSE' ||
      (status === 'VALIDE' && type !== 'AUTRE')
    );
  }

  /** La pièce du gérant d'un établissement validé ne se retire pas. */
  protected removable(type: DocumentType): boolean {
    return this.editable(type) && !(type === 'CNI_GERANT' && this.item()?.status === 'VALIDE');
  }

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

  protected open(document: EstablishmentDocument): void {
    this.failure.set(null);
    openBlob(this.api.downloadMyDocument(this.id, document.id), (error) => this.fail(error));
  }

  protected removeDocument(documentId: string): void {
    this.run(this.api.deleteEstablishmentDocument(this.id, documentId));
  }

  protected resubmit(): void {
    this.run(this.api.resubmitEstablishment(this.id));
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
