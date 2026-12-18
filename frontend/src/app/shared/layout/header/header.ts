import {
  ChangeDetectionStrategy,
  Component,
  computed,
  effect,
  inject,
  signal,
} from '@angular/core';
import { NavigationEnd, Router, RouterLink } from '@angular/router';
import { toSignal } from '@angular/core/rxjs-interop';
import { filter } from 'rxjs';
import { TranslatePipe } from '@ngx-translate/core';
import { AuthSession } from '../../../core/auth/auth-session';
import { FeaturesService } from '../../../core/features/features.service';
import { MeConversationsService } from '../../../api';
import { Button } from '../../ui/button/button';
import { SiteLink } from '../site-link';

// Un lien sans page reste caché (`soon`) jusqu'au lot qui la construit.
const LINKS: readonly SiteLink[] = [
  { label: 'header.rent', path: '/location-voiture' },
  { label: 'header.buy', path: '/voiture-a-vendre' },
  { label: 'header.import', path: '/', feature: 'imports', soon: true },
  { label: 'header.map', path: '/carte' },
  { label: 'header.spots', path: '/', soon: true },
  { label: 'header.tenders', path: '/', feature: 'tenders', soon: true },
];

/** En-tête public, d'après docs/maquettes/Main.dc.html. */
@Component({
  selector: 'pm-header',
  imports: [Button, RouterLink, TranslatePipe],
  templateUrl: './header.html',
  styleUrl: './header.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Header {
  private readonly features = inject(FeaturesService);
  private readonly session = inject(AuthSession);
  private readonly router = inject(Router);

  private readonly conversations = inject(MeConversationsService);
  private readonly navigated = toSignal(
    this.router.events.pipe(filter((event) => event instanceof NavigationEnd)),
  );

  protected readonly user = this.session.user;
  /** F-CLI-52 : messages non lus, relus à chaque changement de page. */
  protected readonly unread = signal(0);

  constructor() {
    effect(() => {
      this.navigated();
      if (this.session.signedIn()) {
        this.conversations.listMyConversations().subscribe({
          next: (inbox) => this.unread.set(inbox.unread),
          error: () => this.unread.set(0),
        });
      } else {
        this.unread.set(0);
      }
    });
  }
  protected readonly isAdmin = computed(() => !!this.user() && this.session.hasRole('ADMIN'));

  protected readonly links = computed(() =>
    LINKS.filter((link) => !link.soon && (!link.feature || this.features.isEnabled(link.feature))),
  );

  protected signOut(): void {
    this.session.logout().subscribe(() => void this.router.navigateByUrl('/'));
  }
}
