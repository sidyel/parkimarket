import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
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
  private readonly router = inject(Router);

  constructor() {
    void this.context.load();
  }

  /** Passer d'un établissement possédé à un établissement géré ferme les pages du propriétaire. */
  protected choose(id: string): void {
    this.context.selectedId.set(id);
    if (
      !this.context.current()?.owner &&
      /\/espace\/(finances|profil|equipe)/.test(this.router.url)
    ) {
      void this.router.navigateByUrl('/espace');
    }
  }
}
