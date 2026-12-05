import { Component, inject } from '@angular/core';
import { Meta, Title } from '@angular/platform-browser';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';

/** Accueil provisoire du lot 0 ; l'accueil complet (maquette Main) arrive avec le catalogue. */
@Component({
  selector: 'pm-home',
  imports: [TranslatePipe],
  templateUrl: './home.html',
  styleUrl: './home.scss',
})
export class Home {
  constructor() {
    const translate = inject(TranslateService);
    inject(Title).setTitle(translate.instant('home.metaTitle'));
    inject(Meta).updateTag({
      name: 'description',
      content: translate.instant('home.metaDescription'),
    });
  }
}
