import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';
import { AuthSession } from '../../../core/auth/auth-session';
import { FeaturesService } from '../../../core/features/features.service';
import { Button } from '../../ui/button/button';
import { SiteLink } from '../site-link';

// Chaque lien recevra son adresse quand sa page existera ; d'ici là, il mène à l'accueil.
const LINKS: readonly SiteLink[] = [
  { label: 'header.rent', path: '/' },
  { label: 'header.buy', path: '/' },
  { label: 'header.import', path: '/', feature: 'imports' },
  { label: 'header.spots', path: '/' },
  { label: 'header.tenders', path: '/', feature: 'tenders' },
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

  protected readonly user = this.session.user;
  protected readonly isAdmin = computed(() => !!this.user() && this.session.hasRole('ADMIN'));

  protected readonly links = computed(() =>
    LINKS.filter((link) => !link.feature || this.features.isEnabled(link.feature)),
  );

  protected signOut(): void {
    this.session.logout().subscribe(() => void this.router.navigateByUrl('/'));
  }
}
