import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { provideApi } from '../api';
import { provideI18n } from '../core/i18n/provide-i18n';
import { CloseEstablishment } from './close-establishment';
import { OwnerContext } from './owner-context';

describe('Fermer mon établissement (F-CLI-06)', () => {
  function setup() {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideI18n(),
        provideHttpClient(),
        provideHttpClientTesting(),
        provideApi(''),
        { provide: OwnerContext, useValue: { load: vi.fn(() => Promise.resolve()) } },
      ],
    });
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
    const fixture = TestBed.createComponent(CloseEstablishment);
    fixture.componentRef.setInput('parkingId', 'p1');
    fixture.componentRef.setInput('name', 'Parking Liberté');
    return {
      fixture,
      navigate,
      http: TestBed.inject(HttpTestingController),
      element: fixture.nativeElement as HTMLElement,
    };
  }

  it('montre les motifs de refus, comme pour la suppression du compte', async () => {
    const { fixture, http, element } = setup();
    await fixture.whenStable();
    element.querySelector<HTMLButtonElement>('[data-close-start]')!.click();
    http
      .expectOne('/api/v1/owner/parkings/p1/closure-check')
      .flush({ closable: false, reasons: ['OPEN_RENTAL', 'OPEN_DISPUTE'] });
    await fixture.whenStable();
    fixture.detectChanges();

    expect([...element.querySelectorAll('[data-reasons] li')].map((li) => li.textContent)).toEqual([
      'Une location est en cours ou à venir.',
      'Un litige est ouvert.',
    ]);
    expect(element.querySelector('[data-close-confirm]')).toBeNull();
  });

  it('recopier le nom ferme l’établissement puis renvoie à Mon compte', async () => {
    const { fixture, http, element, navigate } = setup();
    await fixture.whenStable();
    element.querySelector<HTMLButtonElement>('[data-close-start]')!.click();
    http
      .expectOne('/api/v1/owner/parkings/p1/closure-check')
      .flush({ closable: true, reasons: [] });
    await fixture.whenStable();
    fixture.detectChanges();

    const name = element.querySelector<HTMLInputElement>('input')!;
    name.value = 'Parking Liberté';
    name.dispatchEvent(new Event('input'));
    element.querySelector('form')!.dispatchEvent(new Event('submit'));
    const request = http.expectOne('/api/v1/owner/parkings/p1/close');
    expect(request.request.body).toEqual({ confirmName: 'Parking Liberté' });
    request.flush(null, { status: 204, statusText: 'No Content' });
    await fixture.whenStable();

    expect(navigate).toHaveBeenCalledWith('/mon-compte');
  });
});
