import { ChangeDetectionStrategy, Component, inject, input } from '@angular/core';
import { RouterLink } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';
import { ListingCard as Card } from '../../../api';
import { CompareSelection } from '../../../core/compare/compare-selection';
import { FcfaPipe } from '../../pipes/fcfa.pipe';
import { Badge } from '../badge/badge';

/** Une annonce dans une liste (recherche, établissement, accueil). */
@Component({
  selector: 'pm-listing-card',
  imports: [Badge, FcfaPipe, RouterLink, TranslatePipe],
  templateUrl: './listing-card.html',
  styleUrl: './listing-card.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ListingCard {
  readonly card = input.required<Card>();
  /** La première carte d'une page est l'image principale : chargée sans attendre (UX-20). */
  readonly priority = input(false);
  protected readonly compare = inject(CompareSelection);

  protected toggleCompare(): void {
    const item = this.card();
    this.compare.toggle({ id: item.id, type: item.type, title: item.title });
  }
}
