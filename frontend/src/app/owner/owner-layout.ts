import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';
import { Button } from '../shared/ui/button/button';
import { Field } from '../shared/ui/field/field';
import { FieldControl } from '../shared/ui/field/field-control';
import { OwnerContext } from './owner-context';

/** Espace propriétaire : sélecteur d'établissement et menu latéral (maquette Espace). */
@Component({
  selector: 'pm-owner-layout',
  imports: [Button, Field, FieldControl, RouterLink, RouterLinkActive, RouterOutlet, TranslatePipe],
  templateUrl: './owner-layout.html',
  styleUrls: ['../client/establishments/establishments.scss', './owner-layout.scss'],
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class OwnerLayout {
  protected readonly context = inject(OwnerContext);

  constructor() {
    this.context.load();
  }
}
