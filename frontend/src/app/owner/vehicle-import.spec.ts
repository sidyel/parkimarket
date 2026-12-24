import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideTranslateService } from '@ngx-translate/core';
import { VehicleImport } from './vehicle-import';

const URL = 'http://localhost:8080/api/v1/owner/parkings/p1/vehicles/import';

const result = (preview: boolean, imported: number) => ({
  preview,
  total: 3,
  valid: 2,
  imported,
  unknownModels: ['Lada Niva'],
  rows: [
    { line: 2, status: 'OK', brand: 'Toyota', model: 'Hiace', plate: 'DK-1', knownModel: true },
    { line: 3, status: 'OK', brand: 'Lada', model: 'Niva', plate: 'DK-2', knownModel: false },
    {
      line: 4,
      status: 'ERREUR',
      reason: 'MISSING_BRAND',
      brand: '',
      model: 'Yaris',
      plate: 'DK-3',
      knownModel: false,
    },
  ],
});

/** F-PRO-16 : aperçu du fichier, import des lignes valides, fichier des lignes refusées. */
describe('VehicleImport', () => {
  it('montre l’aperçu, puis importe les lignes valides', () => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), provideTranslateService()],
    });
    const http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(VehicleImport);
    fixture.componentRef.setInput('parkingId', 'p1');
    const imported = vi.fn();
    fixture.componentInstance.imported.subscribe(imported);
    fixture.detectChanges();
    const root = fixture.nativeElement as HTMLElement;

    const input = root.querySelector('[data-import-file]') as HTMLInputElement;
    const file = new File(['Marque;Modèle\nToyota;Hiace'], 'v.csv', { type: 'text/csv' });
    Object.defineProperty(input, 'files', { value: [file] });
    input.dispatchEvent(new Event('change'));

    const preview = http.expectOne((request) => request.url === URL);
    expect(preview.request.method).toBe('POST');
    expect(preview.request.params.get('preview')).toBe('true');
    preview.flush(result(true, 0));
    fixture.detectChanges();
    expect(root.querySelector('[data-import-errors]')?.querySelectorAll('li').length).toBe(1);
    expect(root.querySelector('[data-import-done]')).toBeNull();

    (root.querySelector('[data-import-confirm]') as HTMLButtonElement).click();
    const run = http.expectOne((request) => request.url === URL);
    expect(run.request.params.get('preview')).toBe('false');
    run.flush(result(false, 2));
    fixture.detectChanges();
    expect(root.querySelector('[data-import-done]')).not.toBeNull();
    expect(root.querySelector('[data-import-confirm]')).toBeNull();
    expect(imported).toHaveBeenCalledTimes(1);
    http.verify();
  });

  it('télécharge le fichier modèle', () => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), provideTranslateService()],
    });
    const http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(VehicleImport);
    fixture.componentRef.setInput('parkingId', 'p1');
    fixture.detectChanges();
    URL_STUB();

    (fixture.nativeElement.querySelector('[data-import-template]') as HTMLButtonElement).click();
    http.expectOne(`${URL}/template`).flush(new Blob(['Marque;Modèle\r\n'], { type: 'text/csv' }));
    http.verify();
  });
});

/** Le téléchargement crée une adresse temporaire que jsdom ne sait pas fabriquer. */
function URL_STUB(): void {
  globalThis.URL.createObjectURL = vi.fn(() => 'blob:essai');
  globalThis.URL.revokeObjectURL = vi.fn();
  HTMLAnchorElement.prototype.click = vi.fn();
}
