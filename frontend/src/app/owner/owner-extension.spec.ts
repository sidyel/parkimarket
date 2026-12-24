import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideTranslateService } from '@ngx-translate/core';
import { OwnerExtension } from './owner-extension';

const URL = 'http://localhost:8080/api/v1/owner/reservations/r1/extension';

const extension = (status: string) => ({
  status,
  previousEnd: '2026-12-26T08:00:00Z',
  newEnd: '2026-12-28T08:00:00Z',
  days: 5,
  supplement: 50000,
  commission: 5000,
  online: true,
  answerBy: '2026-12-25T20:00:00Z',
});

/** F-CLI-27 : l'établissement accepte ou refuse la prolongation d'une location en cours. */
describe('OwnerExtension', () => {
  const setup = () => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), provideTranslateService()],
    });
    const http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(OwnerExtension);
    fixture.componentRef.setInput('reservationId', 'r1');
    fixture.detectChanges();
    return { http, fixture, root: fixture.nativeElement as HTMLElement };
  };

  it('accepte une demande en attente', () => {
    const { http, fixture, root } = setup();
    http.expectOne(URL).flush(extension('DEMANDEE'));
    fixture.detectChanges();
    expect(root.querySelector('[data-extension-refuse]')).not.toBeNull();

    (root.querySelector('[data-extension-accept]') as HTMLButtonElement).click();
    http.expectOne(`${URL}/accept`).flush(extension('A_PAYER'));
    fixture.detectChanges();
    expect(root.querySelector('[data-extension-accept]')).toBeNull();
    expect(root.querySelector('[data-extension-status="A_PAYER"]')).not.toBeNull();
    http.verify();
  });

  it('refuse une demande en attente', () => {
    const { http, fixture, root } = setup();
    http.expectOne(URL).flush(extension('DEMANDEE'));
    fixture.detectChanges();

    (root.querySelector('[data-extension-refuse]') as HTMLButtonElement).click();
    http.expectOne(`${URL}/refuse`).flush(extension('REFUSEE'));
    fixture.detectChanges();
    expect(root.querySelector('[data-extension-status="REFUSEE"]')).not.toBeNull();
    http.verify();
  });

  it('ne montre rien sans demande', () => {
    const { http, fixture, root } = setup();
    http.expectOne(URL).flush({}, { status: 404, statusText: 'Not Found' });
    fixture.detectChanges();
    expect(root.querySelector('[data-owner-extension]')).toBeNull();
  });
});
