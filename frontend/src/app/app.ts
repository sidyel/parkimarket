import { Component, computed, inject } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { NavigationEnd, Router, RouterOutlet } from '@angular/router';
import { filter, map } from 'rxjs';
import { ConsentBanner } from './core/tracking/consent-banner';
import { CompareBar } from './shared/ui/compare-bar/compare-bar';
import { Tracking } from './core/tracking/tracking';
import { Footer } from './shared/layout/footer/footer';
import { Header } from './shared/layout/header/header';

@Component({
  selector: 'pm-root',
  imports: [CompareBar, ConsentBanner, Footer, Header, RouterOutlet],
  templateUrl: './app.html',
  styleUrl: './app.scss',
})
export class App {
  private readonly router = inject(Router);

  constructor() {
    // Les balises ne se chargent que dans le navigateur et après accord du visiteur (15.6).
    inject(Tracking).start();
  }

  private readonly url = toSignal(
    this.router.events.pipe(
      filter((event) => event instanceof NavigationEnd),
      map((event) => event.urlAfterRedirects),
    ),
    { initialValue: this.router.url },
  );

  /** L'espace admin a son propre cadre, sans en-tête ni pied de page publics. */
  protected readonly publicFrame = computed(() => !/^\/admin(\/|\?|$)/.test(this.url()));
}
