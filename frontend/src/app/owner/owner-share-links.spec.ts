import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideTranslateService } from '@ngx-translate/core';
import { OwnerContext } from './owner-context';
import { OwnerShareLinks } from './owner-share-links';

const URL = 'http://localhost:8080/api/v1/owner/parkings/p1/share-links';

/** MKT-15 : les liens UTM de l'établissement. */
describe('OwnerShareLinks', () => {
  it('montre un lien par réseau et par annonce, et copie le lien choisi', async () => {
    const written: string[] = [];
    Object.defineProperty(navigator, 'clipboard', {
      configurable: true,
      value: { writeText: (text: string) => (written.push(text), Promise.resolve()) },
    });
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideTranslateService(),
        { provide: OwnerContext, useValue: { selectedId: signal('p1') } },
      ],
    });
    const http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(OwnerShareLinks);
    fixture.detectChanges();
    http.expectOne(URL).flush([
      {
        listingId: 'l1',
        title: 'Toyota Hiace',
        links: [
          {
            channel: 'facebook',
            label: 'Facebook',
            url: 'http://site/vehicule/x?utm_source=facebook&utm_medium=social&utm_campaign=annonce-ab12',
          },
          {
            channel: 'whatsapp',
            label: 'Statut WhatsApp',
            url: 'http://site/vehicule/x?utm_source=whatsapp&utm_medium=status&utm_campaign=annonce-ab12',
          },
        ],
      },
    ]);
    fixture.detectChanges();
    const root = fixture.nativeElement as HTMLElement;
    expect(root.querySelectorAll('[data-links-listing]').length).toBe(1);
    expect(root.querySelectorAll('.links__url').length).toBe(2);

    (root.querySelectorAll('[data-links-copy]')[1] as HTMLButtonElement).click();
    await fixture.whenStable();
    expect(written).toEqual([
      'http://site/vehicule/x?utm_source=whatsapp&utm_medium=status&utm_campaign=annonce-ab12',
    ]);
  });
});
