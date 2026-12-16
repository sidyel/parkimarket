import {
  ChangeDetectionStrategy,
  Component,
  computed,
  effect,
  inject,
  signal,
  untracked,
} from '@angular/core';
import { Title } from '@angular/platform-browser';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { Observable } from 'rxjs';
import { OwnerManagersService, ParkingManager } from '../api';
import { errorMessage } from '../core/errors/error-message';
import { problemCode } from '../core/errors/problem';
import { Button } from '../shared/ui/button/button';
import { Field } from '../shared/ui/field/field';
import { FieldControl } from '../shared/ui/field/field-control';
import { OwnerContext } from './owner-context';

/** Indicatif proposé par défaut, comme à l'inscription (F-CLI-01). */
const DEFAULT_DIAL = '+221';

/** F-PRO-04 : les gestionnaires de l'établissement choisi. */
@Component({
  selector: 'pm-owner-team',
  imports: [Button, Field, FieldControl, TranslatePipe],
  templateUrl: './owner-team.html',
  styleUrls: ['../client/establishments/establishments.scss', './owner-team.scss'],
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class OwnerTeam {
  private readonly api = inject(OwnerManagersService);
  private readonly translate = inject(TranslateService);
  private readonly context = inject(OwnerContext);

  protected readonly managers = signal<readonly ParkingManager[] | null>(null);
  protected readonly phone = signal('');
  protected readonly also = signal<ReadonlySet<string>>(new Set());
  protected readonly removing = signal<string | null>(null);
  protected readonly failure = signal<string | null>(null);
  protected readonly notice = signal<string | null>(null);
  protected readonly busy = signal(false);
  protected readonly others = computed(() =>
    (this.context.items() ?? []).filter(
      (item) => item.owner && item.status === 'VALIDE' && item.id !== this.context.selectedId(),
    ),
  );

  constructor() {
    inject(Title).setTitle(this.translate.instant('team.metaTitle'));
    effect(() => {
      const id = this.context.selectedId();
      if (id) {
        untracked(() => {
          this.managers.set(null);
          this.also.set(new Set());
          this.removing.set(null);
          this.failure.set(null);
          this.notice.set(null);
          this.load(id);
        });
      }
    });
  }

  protected toggle(id: string, checked: boolean): void {
    const next = new Set(this.also());
    if (checked) {
      next.add(id);
    } else {
      next.delete(id);
    }
    this.also.set(next);
  }

  protected invite(event: Event): void {
    event.preventDefault();
    const id = this.context.selectedId();
    const typed = this.phone().trim();
    if (!id || this.busy()) {
      return;
    }
    if (!typed) {
      this.failure.set(this.translate.instant('team.phoneRequired'));
      return;
    }
    const phone = typed.startsWith('+') ? typed : DEFAULT_DIAL + typed;
    this.run(
      this.api.inviteParkingManager(id, { phone, otherParkingIds: [...this.also()] }),
      'team.invited',
      () => {
        this.phone.set('');
        this.also.set(new Set());
      },
    );
  }

  protected remove(manager: ParkingManager, everywhere: boolean): void {
    const id = this.context.selectedId();
    if (!id || this.busy()) {
      return;
    }
    this.run(this.api.removeParkingManager(id, manager.id, everywhere), 'team.removed', () =>
      this.removing.set(null),
    );
  }

  private run(call: Observable<unknown>, notice: string, done: () => void): void {
    const id = this.context.selectedId()!;
    this.failure.set(null);
    this.notice.set(null);
    this.busy.set(true);
    call.subscribe({
      next: () => {
        this.busy.set(false);
        done();
        this.notice.set(this.translate.instant(notice));
        this.load(id);
      },
      error: (error: unknown) => {
        this.busy.set(false);
        this.fail(error);
      },
    });
  }

  private load(parkingId: string): void {
    this.api.listParkingManagers(parkingId).subscribe({
      next: (list) => {
        if (parkingId === this.context.selectedId()) {
          this.managers.set(list);
        }
      },
      error: (error: unknown) => this.fail(error),
    });
  }

  private fail(error: unknown): void {
    this.failure.set(errorMessage(this.translate, problemCode(error)));
  }
}
