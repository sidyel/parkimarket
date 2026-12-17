import { TestBed } from '@angular/core/testing';
import { provideTranslateService, TranslateService } from '@ngx-translate/core';
import { Deadlines } from './deadlines';

describe('pm-deadlines (RG-18, 8.4, 8.7)', () => {
  function render(deadlines: object, audience: 'client' | 'owner') {
    TestBed.configureTestingModule({ providers: [provideTranslateService()] });
    const translate = TestBed.inject(TranslateService);
    translate.setTranslation('fr', {
      deadlines: {
        client: { noShow: 'Présentez-vous avant le {{date}}' },
        owner: { firstRelease: '{{percent}} % le {{date}}' },
      },
    });
    translate.use('fr');
    const fixture = TestBed.createComponent(Deadlines);
    fixture.componentRef.setInput('deadlines', deadlines);
    fixture.componentRef.setInput('audience', audience);
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  }

  it('dit au client jusqu’à quand il est attendu, à l’heure de Dakar', () => {
    const element = render({ noShow: '2026-12-20T10:00:00Z' }, 'client');
    expect(element.textContent).toContain('Présentez-vous avant le 20/12/2026 10:00');
  });

  it('donne à l’établissement la part et la date de la première libération', () => {
    const element = render(
      { firstRelease: '2026-12-21T08:30:00Z', firstReleasePercent: 50 },
      'owner',
    );
    expect(element.textContent).toContain('50 % le 21/12/2026 08:30');
  });

  it('n’affiche rien quand aucun délai ne court', () => {
    expect(render({}, 'client').querySelectorAll('[data-deadline]')).toHaveLength(0);
  });
});
