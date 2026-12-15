import { DOCUMENT } from '@angular/common';
import { Injectable, inject } from '@angular/core';
import { Meta, Title } from '@angular/platform-browser';
import { Observable, catchError, of, shareReplay } from 'rxjs';
import { SeoConfig, SeoService } from '../../api';
import { injectTransferred } from '../http/transferred';

export interface Crumb {
  readonly label: string;
  /** Absent pour la page courante. */
  readonly path?: string;
}

export interface SeoPage {
  /** Page des modèles de l'administrateur (SEO-03) : home, listing_rent, parking… */
  readonly template: string;
  /** Valeurs des variables {titre}, {ville}, {prix}… */
  readonly vars: Readonly<Record<string, string>>;
  /** Adresse canonique, avec « ? » éventuel pour la pagination (SEO-04). */
  readonly path: string;
  /** Filtres et tris : `noindex, follow` (SEO-04). */
  readonly noindex?: boolean;
  readonly image?: string;
  readonly breadcrumbs?: readonly Crumb[];
  /** Données structurées propres à la page (15.2). */
  readonly jsonLd?: readonly object[];
}

const FALLBACK: SeoConfig = { siteUrl: '', siteName: 'ParkiMarket', templates: {} };

/** Dernière adresse d'une image à plusieurs largeurs : la plus grande, pour les partages. */
export function largest(image: { src: string; srcset: string } | undefined): string | undefined {
  return image?.srcset.split(',').pop()?.trim().split(' ')[0] || image?.src;
}

/** SEO-03, SEO-04, SEO-09, MKT-13, 15.2 : tout ce que les robots et les partages lisent. */
@Injectable({ providedIn: 'root' })
export class Seo {
  private readonly title = inject(Title);
  private readonly meta = inject(Meta);
  private readonly document = inject(DOCUMENT);
  private readonly transferred = injectTransferred();

  private readonly config$: Observable<SeoConfig> = this.transferred(
    'seo',
    inject(SeoService).getSeo(),
  ).pipe(
    catchError(() => of(FALLBACK)),
    shareReplay(1),
  );

  apply(page: SeoPage): void {
    this.config$.subscribe((config) => this.render(config, page));
  }

  /** Page qui n'existe pas : ne pas l'indexer. */
  hide(): void {
    this.meta.updateTag({ name: 'robots', content: 'noindex, follow' });
    this.clearCanonical();
  }

  private render(config: SeoConfig, page: SeoPage): void {
    const vars = { ...page.vars, site: config.siteName };
    const text = (kind: string) => fill(config.templates[`${page.template}.${kind}`] ?? '', vars);
    const title = text('title') || config.siteName;
    const description = text('description');
    const url = config.siteUrl + page.path;
    const image = page.image
      ? page.image.startsWith('/')
        ? config.siteUrl + page.image
        : page.image
      : undefined;

    this.title.setTitle(title);
    this.set('description', description);
    this.set('robots', page.noindex ? 'noindex, follow' : 'index, follow');
    this.link('canonical', url);
    // SEO-09 : langue déclarée ; l'anglais s'ajoutera ici avec ses propres adresses.
    this.link('alternate', url, 'fr-SN');
    for (const [property, content] of Object.entries({
      'og:type': 'website',
      'og:site_name': config.siteName,
      'og:locale': 'fr_SN',
      'og:title': title,
      'og:description': description,
      'og:url': url,
      'og:image': image,
    })) {
      this.property(property, content);
    }
    this.set('twitter:card', image ? 'summary_large_image' : 'summary');
    this.json(config, url, page);
  }

  private json(config: SeoConfig, url: string, page: SeoPage): void {
    const crumbs = page.breadcrumbs ?? [];
    const graph: object[] = [
      {
        '@context': 'https://schema.org',
        '@type': 'Organization',
        name: config.siteName,
        url: config.siteUrl,
      },
      {
        '@context': 'https://schema.org',
        '@type': 'WebSite',
        name: config.siteName,
        url: config.siteUrl,
      },
      ...(crumbs.length
        ? [
            {
              '@context': 'https://schema.org',
              '@type': 'BreadcrumbList',
              itemListElement: crumbs.map((crumb, index) => ({
                '@type': 'ListItem',
                position: index + 1,
                name: crumb.label,
                item: crumb.path ? config.siteUrl + crumb.path : url,
              })),
            },
          ]
        : []),
      ...(page.jsonLd ?? []).map((item) => ({ '@context': 'https://schema.org', ...item })),
    ];
    const head = this.document.head;
    this.document.getElementById('pm-jsonld')?.remove();
    const script = this.document.createElement('script');
    script.id = 'pm-jsonld';
    script.type = 'application/ld+json';
    // « < » échappé : le contenu ne peut pas fermer la balise.
    script.textContent = JSON.stringify(graph).replace(/</g, '\\u003c');
    head.appendChild(script);
  }

  private set(name: string, content: string): void {
    this.meta.updateTag({ name, content });
  }

  private property(property: string, content: string | undefined): void {
    if (content) {
      this.meta.updateTag({ property, content });
    } else {
      this.meta.removeTag(`property="${property}"`);
    }
  }

  private link(rel: string, href: string, hreflang?: string): void {
    const selector = `link[rel="${rel}"]${hreflang ? `[hreflang="${hreflang}"]` : ''}`;
    let element = this.document.head.querySelector<HTMLLinkElement>(selector);
    if (!element) {
      element = this.document.createElement('link');
      element.rel = rel;
      if (hreflang) {
        element.hreflang = hreflang;
      }
      this.document.head.appendChild(element);
    }
    element.href = href;
  }

  private clearCanonical(): void {
    this.document.head.querySelector('link[rel="canonical"]')?.remove();
  }
}

/** Remplace {variable} ; une variable absente disparaît, sans laisser d'accolades. */
export function fill(template: string, vars: Readonly<Record<string, string>>): string {
  return template
    .replace(/\{(\w+)\}/g, (_, name: string) => vars[name] ?? '')
    .replace(/\s+/g, ' ')
    .replace(/ ([,.])/g, '$1')
    .trim();
}
