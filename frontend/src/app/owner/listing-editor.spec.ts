import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap } from '@angular/router';
import { provideTranslateService } from '@ngx-translate/core';
import { ListingEditor } from './listing-editor';

const URL = 'http://localhost:8080/api/v1/owner';

const listing = {
  id: 'l1',
  type: 'LOCATION',
  status: 'BROUILLON',
  title: 'Hiace',
  titleCustom: false,
  pendingText: false,
  pendingPhotos: false,
  missing: [],
  rental: {
    pricePerDay: 25000,
    minDays: 1,
    maxDays: 30,
    options: [],
    seasons: [{ name: 'Magal', startsOn: '2026-12-12', endsOn: '2026-12-14', pricePerDay: 35000 }],
  },
};

/** F-PRO-23 : les périodes de tarif saisonnier se modifient dans l'éditeur d'annonce. */
describe('ListingEditor seasons', () => {
  it('affiche les périodes, en ajoute et les envoie à l’enregistrement', () => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideTranslateService(),
        {
          provide: ActivatedRoute,
          useValue: {
            snapshot: {
              paramMap: convertToParamMap({ id: 'l1' }),
              queryParamMap: convertToParamMap({}),
            },
          },
        },
      ],
    });
    const http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(ListingEditor);
    fixture.detectChanges();
    http.expectOne(`${URL}/listings/l1`).flush(listing);
    fixture.detectChanges();
    const root = fixture.nativeElement as HTMLElement;
    expect(root.querySelectorAll('[data-season]').length).toBe(1);

    (root.querySelector('[data-season-add]') as HTMLButtonElement).click();
    fixture.detectChanges();
    const rows = root.querySelectorAll('[data-season]');
    expect(rows.length).toBe(2);
    const fill = (row: Element, name: string, value: string) => {
      const input = row.querySelector(`[formcontrolname="${name}"]`) as HTMLInputElement;
      input.value = value;
      input.dispatchEvent(new Event('input'));
    };
    fill(rows[1], 'startsOn', '2027-01-10');
    fill(rows[1], 'endsOn', '2027-01-12');
    fill(rows[1], 'price', '40000');
    // Une ligne laissée vide n'est pas envoyée.
    (root.querySelector('[data-season-add]') as HTMLButtonElement).click();
    fixture.detectChanges();

    (fixture.componentInstance as unknown as { save(): void }).save();
    const request = http.expectOne(`${URL}/listings/l1`);
    expect(request.request.method).toBe('PUT');
    expect(request.request.body.rental.seasons).toEqual([
      { name: 'Magal', startsOn: '2026-12-12', endsOn: '2026-12-14', pricePerDay: 35000 },
      { name: undefined, startsOn: '2027-01-10', endsOn: '2027-01-12', pricePerDay: 40000 },
    ]);
    request.flush(listing);
    http.verify();
  });
});
