import { DatePipe } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  PLATFORM_ID,
  computed,
  effect,
  inject,
  input,
  signal,
  untracked,
} from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { isPlatformBrowser } from '@angular/common';
import { Title } from '@angular/platform-browser';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { ConversationList, ConversationThread } from '../../api';
import { ReportButton } from '../report-button';
import { errorMessage } from '../../core/errors/error-message';
import { problemCode } from '../../core/errors/problem';
import { openBlob } from '../files/open-blob';
import { Button } from '../ui/button/button';
import { MessagingGateway } from './messaging-gateway';

/** Rafraîchissement du fil ouvert : un message reçu apparaît sans recharger la page. */
const REFRESH_MS = 15_000;

/**
 * F-CLI-52, F-CLI-30 : la messagerie, la même pour le client et pour l'établissement. Les textes sont affichés
 * en texte brut (SEC-09) ; les numéros et e-mails sont masqués par le serveur tant que les coordonnées sont fermées.
 */
@Component({
  selector: 'pm-messages-view',
  imports: [Button, DatePipe, ReportButton, RouterLink, TranslatePipe],
  templateUrl: './messages-view.html',
  styleUrl: './messages-view.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class MessagesView {
  readonly gateway = input.required<MessagingGateway>();
  /** Adresse de la liste, par exemple `/mes-messages`. */
  readonly basePath = input.required<string>();
  /** Change quand l'établissement choisi change : la liste est rechargée. */
  readonly scope = input('');

  private readonly translate = inject(TranslateService);
  private readonly route = inject(ActivatedRoute);
  private readonly browser = isPlatformBrowser(inject(PLATFORM_ID));

  private readonly params = toSignal(this.route.paramMap, { requireSync: true });
  private readonly query = toSignal(this.route.queryParamMap, { requireSync: true });

  protected readonly selectedId = computed(() => this.params().get('id'));
  protected readonly inbox = signal<ConversationList | null>(null);
  protected readonly thread = signal<ConversationThread | null>(null);
  protected readonly text = signal('');
  protected readonly file = signal<File | null>(null);
  protected readonly context = signal<{ kind: 'listing' | 'reservation'; id: string } | null>(null);
  protected readonly failure = signal<string | null>(null);
  protected readonly busy = signal(false);
  protected readonly canSend = computed(
    () => !this.busy() && (this.text().trim().length > 0 || this.file() !== null),
  );

  constructor() {
    inject(Title).setTitle(this.translate.instant('messages.metaTitle'));
    effect(() => {
      this.scope();
      untracked(() => this.loadInbox());
    });
    effect(() => {
      const id = this.selectedId();
      const query = this.query();
      untracked(() => {
        this.thread.set(null);
        this.text.set('');
        this.file.set(null);
        this.failure.set(null);
        const listing = query.get('annonce');
        const reservation = query.get('reservation');
        this.context.set(
          reservation
            ? { kind: 'reservation', id: reservation }
            : listing
              ? { kind: 'listing', id: listing }
              : null,
        );
        if (id) {
          this.loadThread(id);
        }
      });
    });
    if (this.browser) {
      const timer = setInterval(() => this.refresh(), REFRESH_MS);
      inject(DestroyRef).onDestroy(() => clearInterval(timer));
    }
  }

  private loadInbox(): void {
    this.gateway()
      .list()
      .subscribe({
        next: (inbox) => this.inbox.set(inbox),
        error: () => this.inbox.set({ unread: 0, items: [] }),
      });
  }

  private loadThread(id: string): void {
    this.gateway()
      .get(id)
      .subscribe({
        next: (thread) => {
          this.thread.set(thread);
          this.loadInbox();
        },
        error: (error: unknown) =>
          this.failure.set(errorMessage(this.translate, problemCode(error))),
      });
  }

  private refresh(): void {
    const id = this.selectedId();
    if (id && !this.busy()) {
      this.gateway()
        .get(id)
        .subscribe({ next: (thread) => this.thread.set(thread), error: () => undefined });
    }
    this.loadInbox();
  }

  protected pick(event: Event): void {
    const input = event.target as HTMLInputElement;
    this.file.set(input.files?.item(0) ?? null);
  }

  protected dropContext(): void {
    this.context.set(null);
  }

  protected send(event: Event): void {
    event.preventDefault();
    const id = this.selectedId();
    if (!id || !this.canSend()) {
      return;
    }
    const context = this.context();
    this.busy.set(true);
    this.failure.set(null);
    this.gateway()
      .send(id, {
        text: this.text(),
        file: this.file(),
        listingId: context?.kind === 'listing' ? context.id : undefined,
        reservationId: context?.kind === 'reservation' ? context.id : undefined,
      })
      .subscribe({
        next: (thread) => {
          this.thread.set(thread);
          this.text.set('');
          this.file.set(null);
          this.context.set(null);
          this.busy.set(false);
          this.loadInbox();
        },
        error: (error: unknown) => {
          this.busy.set(false);
          this.failure.set(errorMessage(this.translate, problemCode(error)));
        },
      });
  }

  protected open(messageId: string): void {
    const id = this.selectedId();
    if (id) {
      openBlob(this.gateway().attachment(id, messageId), (error) =>
        this.failure.set(errorMessage(this.translate, problemCode(error))),
      );
    }
  }
}
