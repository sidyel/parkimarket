import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TransferState } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideApi } from '../../api';
import { LAUNCH_FEATURES } from '../testing/features.fixture';
import { FEATURES_STATE_KEY, FeaturesService } from './features.service';

describe('FeaturesService (9.7)', () => {
  beforeEach(() =>
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), provideApi('')],
    }),
  );

  const request = () => TestBed.inject(HttpTestingController).expectOne('/api/v1/public/features');

  it('lit les drapeaux depuis l’API', () => {
    const service = TestBed.inject(FeaturesService);
    expect(service.status()).toBe('loading');
    expect(service.isEnabled('paymentSecure')).toBe(false);

    request().flush(LAUNCH_FEATURES);

    expect(service.status()).toBe('ready');
    expect(service.isEnabled('paymentSecure')).toBe(true);
    expect(service.isEnabled('tenders')).toBe(false);
  });

  it('signale l’échec puis sait réessayer', () => {
    const service = TestBed.inject(FeaturesService);
    request().flush(null, { status: 503, statusText: 'Unavailable' });
    expect(service.status()).toBe('error');

    service.load();
    request().flush(LAUNCH_FEATURES);

    expect(service.status()).toBe('ready');
  });

  it('reprend les drapeaux du rendu serveur sans rappeler l’API (ENF-07)', () => {
    TestBed.inject(TransferState).set(FEATURES_STATE_KEY, LAUNCH_FEATURES);

    const service = TestBed.inject(FeaturesService);

    TestBed.inject(HttpTestingController).expectNone('/api/v1/public/features');
    expect(service.status()).toBe('ready');
  });
});
