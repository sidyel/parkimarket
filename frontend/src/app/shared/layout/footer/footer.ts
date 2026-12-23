import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { catchError, of } from 'rxjs';
import { ContentService, PublicPageSummary } from '../../../api';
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
      { label: 'footer.clients.rent', path: '/location-voiture' },
      { label: 'footer.clients.buy', path: '/voiture-a-vendre' },
      { label: 'footer.clients.import', path: '/', feature: 'imports', soon: true },
      { label: 'footer.clients.tender', path: '/', feature: 'tenders', soon: true },
    ],
  },
  {
    title: 'footer.owners.title',
    links: [
      { label: 'footer.owners.open', path: '/etablissements/demande' },
      { label: 'footer.owners.foreign', path: '/', feature: 'imports', soon: true },
      { label: 'footer.owners.tenders', path: '/', feature: 'tenders', soon: true },
    ],
  },
  {
    title: 'footer.help.title',
    links: [
      { label: 'footer.help.howItWorks', path: '/', soon: true },
      { label: 'footer.help.securePayment', path: '/', feature: 'paymentSecure', soon: true },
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
  private readonly pages = toSignal(
    inject(ContentService)
      .listPublicPages()
      .pipe(catchError(() => of<PublicPageSummary[]>([]))),
    { initialValue: [] as PublicPageSummary[] },
  );

  protected readonly columns = computed(() =>
    COLUMNS.map((column) => ({
      title: column.title,
      links: [
        ...column.links.filter(
          (link) => !link.soon && (!link.feature || this.features.isEnabled(link.feature)),
        ),
        // F-ADM-51 : les pages publiées (CGU, FAQ, contact…) rejoignent la colonne d'aide.
        ...(column.title === 'footer.help.title' ? this.pageLinks() : []),
      ],
    })),
  );

  private readonly pageLinks = computed<readonly SiteLink[]>(() => {
    const pages = this.pages();
    const fixed = pages
      .filter((page) => page.kind !== 'GUIDE')
      .map((page) => ({ label: page.slug, text: page.title, path: `/${page.slug}` }));
    return pages.some((page) => page.kind === 'GUIDE')
      ? [{ label: 'content.guides', path: '/guides' }, ...fixed]
      : fixed;
  });
}
