import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { TranslatePipe } from '@ngx-translate/core';
import { ReservationDeadlines } from '../../../api';

interface Line {
  key: string;
  at: string;
  percent?: number;
}

/**
 * Les heures limites d'une réservation, dites à celui qu'elles concernent. Elles viennent de la réservation, où elles
 * ont été enregistrées au démarrage du compte à rebours : rien n'est recalculé ici.
 */
@Component({
  selector: 'pm-deadlines',
  imports: [DatePipe, TranslatePipe],
  template: `
    @for (line of lines(); track line.key) {
      <p class="deadline" [attr.data-deadline]="line.key">
        {{
          'deadlines.' + audience() + '.' + line.key
            | translate
              : {
                  date: (line.at | date: 'dd/MM/yyyy HH:mm' : 'Africa/Dakar'),
                  percent: line.percent,
                }
        }}
      </p>
    }
  `,
  styles: `
    :host {
      display: grid;
      gap: var(--space-1);
    }

    :host:empty {
      display: none;
    }

    .deadline {
      margin: 0;
      font-size: 0.875rem;
      color: var(--ink-muted);
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Deadlines {
  readonly deadlines = input<ReservationDeadlines>();
  readonly audience = input.required<'client' | 'owner'>();

  protected readonly lines = computed<Line[]>(() => {
    const d = this.deadlines();
    if (!d) {
      return [];
    }
    const lines: Line[] = [];
    const add = (key: string, at: string | undefined, percent?: number) => {
      if (at) {
        lines.push({ key, at, percent });
      }
    };
    add('confirmation', d.confirmation);
    add('noShow', d.noShow);
    add('clientConfirmation', d.clientConfirmation);
    add('firstRelease', d.firstRelease, d.firstReleasePercent);
    add('release', d.release);
    return lines;
  });
}
