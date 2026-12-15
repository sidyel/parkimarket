import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { FormControl, FormGroup, ReactiveFormsModule } from '@angular/forms';
import { Meta, Title } from '@angular/platform-browser';
import { Router, RouterLink } from '@angular/router';
import { LucideSearch, LucideShieldCheck, LucideTag, LucideWallet } from '@lucide/angular';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { catchError, of } from 'rxjs';
import { Home as HomeData, PublicHomeService, ReferentialsService } from '../../api';
import { injectTransferred } from '../../core/http/transferred';
import { Button } from '../../shared/ui/button/button';
import { Field } from '../../shared/ui/field/field';
import { FieldControl } from '../../shared/ui/field/field-control';
import { ListingCard } from '../../shared/ui/listing-card/listing-card';

const NONE: HomeData = { featured: [], parkings: [], cities: [] };

/** F-CLI-10, SEO-22, d'après docs/maquettes/Main.dc.html. */
@Component({
  selector: 'pm-home',
  imports: [
    Button,
    Field,
    FieldControl,
    ListingCard,
    LucideSearch,
    LucideShieldCheck,
    LucideTag,
    LucideWallet,
    ReactiveFormsModule,
    RouterLink,
    TranslatePipe,
  ],
  templateUrl: './home.html',
  styleUrl: './home.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Home {
  private readonly router = inject(Router);
  private readonly transferred = injectTransferred();

  protected readonly offer = signal<'LOCATION' | 'VENTE'>('LOCATION');
  protected readonly form = new FormGroup({ city: new FormControl('', { nonNullable: true }) });

  protected readonly page = toSignal(
    this.transferred(
      'home',
      inject(PublicHomeService)
        .getHome()
        .pipe(catchError(() => of(NONE))),
    ),
    { initialValue: null },
  );
  protected readonly cities = toSignal(
    this.transferred('home:cities', inject(ReferentialsService).listReferential('cities')),
    { initialValue: [] },
  );
  protected readonly categories = toSignal(
    this.transferred('home:categories', inject(ReferentialsService).listReferential('categories')),
    { initialValue: [] },
  );
  protected readonly skeletons = [1, 2, 3, 4];

  constructor() {
    const translate = inject(TranslateService);
    inject(Title).setTitle(translate.instant('home.metaTitle'));
    inject(Meta).updateTag({
      name: 'description',
      content: translate.instant('home.metaDescription'),
    });
  }

  protected search(): void {
    const base = this.offer() === 'VENTE' ? 'voiture-a-vendre' : 'location-voiture';
    const city = this.form.controls.city.value;
    void this.router.navigate(['/', base, ...(city ? [city] : [])]);
  }
}
