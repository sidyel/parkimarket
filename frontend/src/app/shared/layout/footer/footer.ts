import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';
import { FeaturesService } from '../../../core/features/features.service';
import { SiteLink } from '../site-link';

interface FooterColumn {
  readonly title: string;
  readonly links: readonly SiteLink[];
}

const COLUMNS: readonly FooterColumn[] = [
  {
    title: 'footer.clients.title',
    links: [
      { label: 'footer.clients.rent', path: '/' },
      { label: 'footer.clients.buy', path: '/' },
      { label: 'footer.clients.import', path: '/', feature: 'imports' },
      { label: 'footer.clients.tender', path: '/', feature: 'tenders' },
    ],
  },
  {
    title: 'footer.owners.title',
    links: [
      { label: 'footer.owners.open', path: '/' },
      { label: 'footer.owners.foreign', path: '/', feature: 'imports' },
      { label: 'footer.owners.tenders', path: '/', feature: 'tenders' },
    ],
  },
  {
    title: 'footer.help.title',
    links: [
      { label: 'footer.help.howItWorks', path: '/' },
      { label: 'footer.help.securePayment', path: '/', feature: 'paymentSecure' },
      { label: 'footer.help.contact', path: '/' },
      { label: 'footer.help.terms', path: '/' },
    ],
  },
];

/** Pied de page public, d'après docs/maquettes/Main.dc.html. */
@Component({
  selector: 'pm-footer',
  imports: [RouterLink, TranslatePipe],
  templateUrl: './footer.html',
  styleUrl: './footer.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Footer {
  private readonly features = inject(FeaturesService);

  protected readonly columns = computed(() =>
    COLUMNS.map((column) => ({
      title: column.title,
      links: column.links.filter((link) => !link.feature || this.features.isEnabled(link.feature)),
    })),
  );
}
