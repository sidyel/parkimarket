import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideI18n } from '../core/i18n/provide-i18n';
import { OwnerContext } from './owner-context';
import { OwnerVisibility } from './owner-visibility';

describe('Visibilité sur Google (SEO-23)', () => {
  function render(current: { slug: string } | null) {
    TestBed.configureTestingModule({
      providers: [provideI18n(), { provide: OwnerContext, useValue: { current: signal(current) } }],
    });
    const fixture = TestBed.createComponent(OwnerVisibility);
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  }

  it('explique les quatre étapes et donne le lien de la page ParkiMarket de l’établissement', async () => {
    const element = render({ slug: 'parc-argent' });
    await Promise.resolve();

    expect(element.querySelectorAll('[data-gbp-steps] li').length).toBe(4);
    expect(element.querySelector('[data-gbp-link]')?.textContent).toBe(
      `${window.location.origin}/etablissement/parc-argent`,
    );
  });

  it('n’affiche aucun lien tant que l’établissement n’est pas connu', () => {
    const element = render(null);
    expect(element.querySelector('[data-gbp-link]')).toBeNull();
    expect(element.querySelectorAll('[data-gbp-steps] li').length).toBe(4);
  });
});
