import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { TranslatePipe } from '@ngx-translate/core';
import { OwnerContext } from './owner-context';

/**
 * SEO-23 : aide pour créer la fiche Google Business Profile de l'établissement avec un lien vers sa page ParkiMarket.
 * Rien n'est obligatoire : c'est une aide, l'établissement la suit quand il veut.
 */
@Component({
  selector: 'pm-owner-visibility',
  imports: [TranslatePipe],
  template: `
    <div class="pm-container">
      <h1 class="heading-1">{{ 'owner.visibility.title' | translate }}</h1>
      <p>{{ 'owner.visibility.intro' | translate }}</p>
      <ol data-gbp-steps>
        <li>{{ 'owner.visibility.step1' | translate }}</li>
        <li>{{ 'owner.visibility.step2' | translate }}</li>
        <li>{{ 'owner.visibility.step3' | translate }}</li>
        <li>{{ 'owner.visibility.step4' | translate }}</li>
      </ol>
      @if (link(); as url) {
        <p>
          {{ 'owner.visibility.yourLink' | translate }}
          <strong data-gbp-link>{{ url }}</strong>
        </p>
      }
    </div>
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class OwnerVisibility {
  private readonly context = inject(OwnerContext);

  protected readonly link = computed(() => {
    const slug = this.context.current()?.slug;
    return slug ? `${window.location.origin}/etablissement/${slug}` : null;
  });
}
