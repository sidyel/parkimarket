import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ReferentialItem, provideApi } from '../../api';
import { provideI18n } from '../../core/i18n/provide-i18n';
import { AdminReferentials } from './referentials';

const PUBLIC = '/api/v1/public/referentials';
const ADMIN = '/api/v1/admin/referentials';
const TOYOTA: ReferentialItem = { id: 'b1', name: 'Toyota' };

describe('Référentiels de l’administrateur (F-ADM-23)', () => {
  beforeEach(() =>
    TestBed.configureTestingModule({
      providers: [provideI18n(), provideHttpClient(), provideHttpClientTesting(), provideApi('')],
    }),
  );

  async function render() {
    const http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(AdminReferentials);
    http.expectOne(`${PUBLIC}/brands`).flush([TOYOTA]);
    await fixture.whenStable();
    const element = fixture.nativeElement as HTMLElement;
    const settle = async () => {
      fixture.detectChanges();
      await fixture.whenStable();
    };
    const button = (text: string) =>
      [...element.querySelectorAll('button')].find(
        (candidate) =>
          candidate.textContent!.trim() === text || candidate.getAttribute('aria-label') === text,
      )!;
    const click = async (text: string) => {
      button(text).click();
      await settle();
    };
    const type = (selector: string, value: string) => {
      const input = element.querySelector<HTMLInputElement>(selector)!;
      input.value = value;
      input.dispatchEvent(new Event(input.tagName === 'SELECT' ? 'change' : 'input'));
    };
    const submit = async () => {
      element.querySelector('form')!.dispatchEvent(new Event('submit'));
      await settle();
    };
    return { http, element, click, type, submit, settle };
  }

  it('ajoute une marque puis relit la liste', async () => {
    const { http, element, type, submit, settle } = await render();
    expect(element.textContent).toContain('Toyota');

    type('[formcontrolname=name]', 'Chery');
    await submit();
    const request = http.expectOne(`${ADMIN}/brands`);
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual({ name: 'Chery' });
    request.flush({ id: 'b2', name: 'Chery' });
    http.expectOne(`${PUBLIC}/brands`).flush([{ id: 'b2', name: 'Chery' }, TOYOTA]);
    await settle();

    expect(element.textContent).toContain('Chery');
    expect(element.querySelector<HTMLButtonElement>('button[type=submit]')!.disabled).toBe(false);
  });

  it('ajoute un modèle à la marque choisie, avec sa catégorie', async () => {
    const { http, click, type, submit, settle } = await render();

    await click('Modèles');
    http.expectOne(`${PUBLIC}/categories`).flush([{ id: 'c1', name: 'SUV' }]);
    http.expectOne(`${PUBLIC}/brands`).flush([TOYOTA]);
    http.expectOne(`${PUBLIC}/models?parentId=b1`).flush([]);
    await settle();
    type('[formcontrolname=name]', 'Raize');
    type('[formcontrolname=categoryId]', 'c1');
    await submit();

    const request = http.expectOne(`${ADMIN}/models`);
    expect(request.request.body).toEqual({ name: 'Raize', parentId: 'b1', categoryId: 'c1' });
  });

  it('demande confirmation avant de supprimer et affiche le refus de l’API', async () => {
    const { http, element, click, settle } = await render();

    await click('Supprimer Toyota');
    http.expectNone(`${ADMIN}/brands/b1`);
    await click('Confirmer la suppression');
    http
      .expectOne(`${ADMIN}/brands/b1`)
      .flush({ code: 'REFERENTIAL_IN_USE' }, { status: 409, statusText: 'Conflict' });
    await settle();

    expect(element.querySelector('[role=alert]')!.textContent).toContain('encore utilisé');
  });
});
