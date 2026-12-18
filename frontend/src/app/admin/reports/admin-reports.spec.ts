import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { provideApi } from '../../api';
import { provideI18n } from '../../core/i18n/provide-i18n';
import { AdminReports } from './admin-reports';

const REPORTS = '/api/v1/admin/reports';
const report = (subjectUserId: string | null) => ({
  id: 'r1',
  targetType: 'MESSAGE',
  targetId: 'm1',
  reason: 'ABUS',
  status: 'OUVERT',
  createdAt: '2026-12-18T10:00:00Z',
  subjectUserId,
});

describe('Signalements : décisions de l’administrateur (F-ADM-22)', () => {
  beforeEach(() =>
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideI18n(),
        provideHttpClient(),
        provideHttpClientTesting(),
        provideApi(''),
      ],
    }),
  );

  async function open(subject: string | null) {
    const http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(AdminReports);
    http.expectOne(`${REPORTS}?open=true`).flush([report(subject)]);
    await fixture.whenStable();
    fixture.detectChanges();
    return { http, fixture, element: fixture.nativeElement as HTMLElement };
  }

  it('avertit la personne visée avec le texte de l’admin, seulement si le texte est écrit', async () => {
    const { http, fixture, element } = await open('u9');
    const warn = element.querySelector<HTMLButtonElement>('[data-warn]')!;
    expect(warn.disabled).toBe(true);

    const text = element.querySelector<HTMLTextAreaElement>('textarea')!;
    text.value = 'Merci de rester courtois.';
    text.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    expect(warn.disabled).toBe(false);
    warn.click();

    const request = http.expectOne(`${REPORTS}/r1/handle`);
    expect(request.request.body.decision).toBe('AVERTIR');
    expect(request.request.body.warning).toBe('Merci de rester courtois.');
    request.flush(report('u9'));
    http.expectOne(`${REPORTS}?open=true`).flush([]);
  });

  it('« Suspendre » enregistre la décision puis ouvre la fiche de la personne', async () => {
    const { http, element } = await open('u9');
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);

    element.querySelector<HTMLButtonElement>('[data-suspend]')!.click();

    const request = http.expectOne(`${REPORTS}/r1/handle`);
    expect(request.request.body.decision).toBe('SUSPENDRE');
    request.flush(report('u9'));
    expect(navigate).toHaveBeenCalledWith(['/admin/utilisateurs', 'u9']);
  });

  it('sans personne identifiée, on ne peut que classer', async () => {
    const { element } = await open(null);
    expect(element.querySelector<HTMLButtonElement>('[data-warn]')!.disabled).toBe(true);
    expect(element.querySelector<HTMLButtonElement>('[data-suspend]')!.disabled).toBe(true);
    expect(element.querySelector<HTMLButtonElement>('[data-close]')!.disabled).toBe(false);
  });
});
