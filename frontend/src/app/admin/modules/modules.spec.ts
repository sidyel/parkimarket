import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { AdminFeatures, provideApi } from '../../api';
import { FeaturesService } from '../../core/features/features.service';
import { provideI18n } from '../../core/i18n/provide-i18n';
import { LAUNCH_FEATURES } from '../../core/testing/features.fixture';
import { AdminModules } from './modules';

const LAUNCH_STATE: AdminFeatures = {
  ...LAUNCH_FEATURES,
  availableFromLot: { subscriptions: 6, promotions: 6, tenders: 7, imports: 8 },
};

describe('Modules de l’administrateur (9.7, F-ADM-53)', () => {
  const load = vi.fn();

  beforeEach(() => {
    load.mockReset();
    TestBed.configureTestingModule({
      providers: [
        provideI18n(),
        provideHttpClient(),
        provideHttpClientTesting(),
        provideApi(''),
        { provide: FeaturesService, useValue: { load } },
      ],
    });
  });

  async function render(state: AdminFeatures = LAUNCH_STATE) {
    const http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(AdminModules);
    http.expectOne('/api/v1/admin/features').flush(state);
    await fixture.whenStable();
    const element = fixture.nativeElement as HTMLElement;
    const check = (name: string) => element.querySelector<HTMLInputElement>(`#module-${name}`)!;
    const toggle = async (name: string) => {
      check(name).click();
      await fixture.whenStable();
    };
    const save = async () => {
      element.querySelector('form')!.dispatchEvent(new Event('submit'));
      await fixture.whenStable();
    };
    const button = () => element.querySelector<HTMLButtonElement>('button[type=submit]')!;
    return { http, element, check, toggle, save, button, fixture };
  }

  it('affiche l’état des six modules et n’enregistre rien tant que rien ne change', async () => {
    const { element, check, button } = await render();

    expect(element.querySelectorAll('input[type=checkbox]')).toHaveLength(6);
    expect(check('paymentSecure').checked).toBe(true);
    expect(check('tenders').checked).toBe(false);
    expect(button().disabled).toBe(true);
  });

  it('envoie l’état complet puis recharge les drapeaux publics', async () => {
    const { http, toggle, save, element, check, fixture } = await render();

    await toggle('paymentDirect');
    await save();
    const request = http.expectOne('/api/v1/admin/features');
    expect(request.request.method).toBe('PUT');
    expect(request.request.body).toEqual({ ...LAUNCH_FEATURES, paymentDirect: false });
    request.flush({ ...LAUNCH_STATE, paymentDirect: false });
    fixture.detectChanges();
    await fixture.whenStable();

    expect(load).toHaveBeenCalled();
    expect(check('paymentDirect').checked).toBe(false);
    expect(element.textContent).toContain('Modifications enregistrées.');
  });

  it('grise les modules pas encore construits avec leur lot', async () => {
    const { element, check, toggle } = await render();

    for (const name of ['subscriptions', 'promotions', 'tenders', 'imports']) {
      expect(check(name).disabled).toBe(true);
    }
    expect(check('paymentSecure').disabled).toBe(false);
    expect(element.textContent).toContain('Disponible au lot 7');
    expect(element.textContent).toContain('Disponible au lot 8');
    expect(element.textContent).toContain('Disponible au lot 6');
    await toggle('tenders');
    expect(check('tenders').checked).toBe(false);
  });

  it('ne laisse pas couper le dernier mode de paiement', async () => {
    const { check, toggle } = await render();

    await toggle('paymentDirect');

    expect(check('paymentDirect').checked).toBe(false);
    expect(check('paymentSecure').disabled).toBe(true);
    expect(check('paymentSecure').checked).toBe(true);
  });

  it('affiche le refus de l’API', async () => {
    const { http, toggle, save, element, fixture } = await render();

    await toggle('paymentDirect');
    await save();
    http
      .expectOne('/api/v1/admin/features')
      .flush({ code: 'PAYMENT_MODE_REQUIRED' }, { status: 409, statusText: 'Conflict' });
    fixture.detectChanges();
    await fixture.whenStable();

    expect(element.querySelector('[role=alert]')!.textContent).toContain('mode de paiement');
  });

  it('propose de réessayer si le chargement échoue', async () => {
    const http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(AdminModules);
    http.expectOne('/api/v1/admin/features').flush(null, { status: 500, statusText: 'Error' });
    await fixture.whenStable();

    const element = fixture.nativeElement as HTMLElement;
    expect(element.querySelector('[role=alert]')).not.toBeNull();
    element.querySelector<HTMLButtonElement>('button')!.click();
    http.expectOne('/api/v1/admin/features').flush(LAUNCH_STATE);
    await fixture.whenStable();
    expect(element.querySelectorAll('input[type=checkbox]')).toHaveLength(6);
  });
});
