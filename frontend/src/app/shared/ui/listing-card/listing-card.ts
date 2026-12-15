import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { RouterLink } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';
import { ListingCard as Card } from '../../../api';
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
}
