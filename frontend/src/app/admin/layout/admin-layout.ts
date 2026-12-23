import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';
import { AuthSession } from '../../core/auth/auth-session';

/** Cadre de l'espace admin : menu latéral sombre (docs/maquettes/Espace.dc.html). */
@Component({
  selector: 'pm-admin-layout',
  imports: [RouterLink, RouterLinkActive, RouterOutlet, TranslatePipe],
  templateUrl: './admin-layout.html',
  styleUrl: './admin-layout.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AdminLayout {
  private readonly session = inject(AuthSession);
  private readonly router = inject(Router);

  protected readonly links = [
    { path: '/admin/a-traiter', label: 'admin.nav.inbox' },
    { path: '/admin/tableau-de-bord', label: 'admin.nav.dashboard' },
    { path: '/admin/etablissements', label: 'admin.nav.parkings' },
    { path: '/admin/transactions', label: 'admin.nav.transactions' },
    { path: '/admin/finances', label: 'admin.nav.finances' },
    { path: '/admin/commissions', label: 'admin.nav.commissions' },
    { path: '/admin/referentiels', label: 'admin.nav.referentials' },
    { path: '/admin/utilisateurs', label: 'admin.nav.users' },
    { path: '/admin/identites', label: 'admin.nav.identities' },
    { path: '/admin/referencement', label: 'admin.nav.seo' },
    { path: '/admin/pages', label: 'admin.nav.pages' },
    { path: '/admin/mesure', label: 'admin.nav.tracking' },
    { path: '/admin/modules', label: 'admin.nav.modules' },
    { path: '/admin/parametres', label: 'admin.nav.settings' },
    { path: '/admin/avis', label: 'admin.nav.reviews' },
    { path: '/admin/signalements', label: 'admin.nav.reports' },
    { path: '/admin/journal', label: 'admin.nav.audit' },
  ];

  protected signOut(): void {
    this.session.logout().subscribe(() => void this.router.navigateByUrl('/'));
  }
}
