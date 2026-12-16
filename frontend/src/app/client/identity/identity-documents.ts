import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { Identity, IdentityDocument, MeIdentityService } from '../../api';
import { errorMessage } from '../../core/errors/error-message';
import { problemCode } from '../../core/errors/problem';
import { Badge } from '../../shared/ui/badge/badge';
import { Button } from '../../shared/ui/button/button';

type Kind = 'identity' | 'license';

/**
 * F-CLI-05, RG-14 : la pièce d'identité et le permis du client. Utilisé dans « Mon compte » et dans la
 * réservation sans chauffeur. Seuls le fichier et, pour le permis, sa fin de validité sont demandés.
 */
@Component({
  selector: 'pm-identity-documents',
  imports: [Badge, Button, DatePipe, FormsModule, TranslatePipe],
  templateUrl: './identity-documents.html',
  styleUrl: './identity-documents.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class IdentityDocuments {
  private readonly api = inject(MeIdentityService);
  private readonly translate = inject(TranslateService);

  protected readonly kinds: Kind[] = ['identity', 'license'];
  protected readonly identity = signal<Identity | null>(null);
  protected readonly busy = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly identityType = signal<'CNI' | 'PASSEPORT'>('CNI');
  protected readonly expiresOn = signal('');
  protected readonly documents = computed(() => {
    const all = this.identity()?.documents ?? [];
    return {
      identity: all.find((document) => document.type !== 'PERMIS') ?? null,
      license: all.find((document) => document.type === 'PERMIS') ?? null,
    };
  });

  constructor() {
    this.load();
  }

  private load(): void {
    this.api.getMyIdentity().subscribe({
      next: (identity) => this.identity.set(identity),
      error: (failure: unknown) => this.fail(failure),
    });
  }

  protected tone(document: IdentityDocument): 'verified' | 'pending' | 'danger' {
    switch (document.status) {
      case 'VALIDE':
        return 'verified';
      case 'REFUSE':
        return 'danger';
      default:
        return 'pending';
    }
  }

  protected send(kind: Kind, input: HTMLInputElement): void {
    const file = input.files?.[0];
    input.value = '';
    if (!file) {
      return;
    }
    const license = kind === 'license';
    this.error.set(null);
    this.busy.set(true);
    this.api
      .uploadIdentityDocument(
        license ? 'PERMIS' : this.identityType(),
        file,
        undefined,
        license ? this.expiresOn() : undefined,
      )
      .subscribe({
        next: () => {
          this.busy.set(false);
          this.load();
        },
        error: (failure: unknown) => this.fail(failure),
      });
  }

  protected remove(document: IdentityDocument): void {
    this.error.set(null);
    this.busy.set(true);
    this.api.deleteIdentityDocument(document.id).subscribe({
      next: () => {
        this.busy.set(false);
        this.load();
      },
      error: (failure: unknown) => this.fail(failure),
    });
  }

  private fail(failure: unknown): void {
    this.busy.set(false);
    const code = problemCode(failure);
    const own = `identity.errors.${code}`;
    const translated = this.translate.instant(own);
    this.error.set(translated !== own ? translated : errorMessage(this.translate, code));
  }
}
