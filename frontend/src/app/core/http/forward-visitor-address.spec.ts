import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { REQUEST_CONTEXT } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { forwardVisitorAddress } from './forward-visitor-address';

describe('Transmission de l’adresse du visiteur à l’API (SEC-04)', () => {
  function call(context: unknown) {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([forwardVisitorAddress])),
        provideHttpClientTesting(),
        ...(context === undefined ? [] : [{ provide: REQUEST_CONTEXT, useValue: context }]),
      ],
    });
    TestBed.inject(HttpClient).get('/api/v1/public/features').subscribe();
    return TestBed.inject(HttpTestingController).expectOne('/api/v1/public/features');
  }

  it('ajoute l’adresse reçue par le serveur de rendu', () => {
    const request = call({ forwardedFor: '203.0.113.7' });
    expect(request.request.headers.get('X-Forwarded-For')).toBe('203.0.113.7');
  });

  it('n’ajoute rien dans le navigateur', () => {
    expect(call(undefined).request.headers.has('X-Forwarded-For')).toBe(false);
  });

  it('n’ajoute rien quand le serveur ne connaît pas l’adresse', () => {
    expect(call({}).request.headers.has('X-Forwarded-For')).toBe(false);
  });
});
