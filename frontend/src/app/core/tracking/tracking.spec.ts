import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideApi } from '../../api';
import { Consent } from './consent';
import { Tracking } from './tracking';

describe('Mesure (MKT-01, MKT-02, MKT-10, 15.6)', () => {
  beforeEach(() => {
    localStorage.clear();
    delete (window as { dataLayer?: unknown[] }).dataLayer;
    delete (window as { fbq?: unknown }).fbq;
    document.head
      .querySelectorAll('script[src*="googletagmanager"],script[src*="facebook"]')
      .forEach((s) => s.remove());
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), provideApi('')],
    });
  });

  const scripts = () =>
    document.head.querySelectorAll('script[src*="googletagmanager"],script[src*="facebook"]');

  it('ne charge aucune balise tant que le visiteur n’a pas répondu', () => {
    const http = TestBed.inject(HttpTestingController);
    TestBed.inject(Tracking).start();
    http
      .expectOne('/api/v1/public/tracking')
      .flush({ google: { gtmId: 'GTM-ABC1234' }, meta: { pixelId: '123' } });
    expect(scripts().length).toBe(0);
  });

  it('charge Google après accord de la mesure et Meta seulement après accord de la publicité', () => {
    const http = TestBed.inject(HttpTestingController);
    const consent = TestBed.inject(Consent);
    const tracking = TestBed.inject(Tracking);
    tracking.start();
    http
      .expectOne('/api/v1/public/tracking')
      .flush({ google: { gtmId: 'GTM-ABC1234' }, meta: { pixelId: '123' } });
    consent.save({ analytics: true, ads: false });
    TestBed.tick();
    const sources = [...scripts()].map((script) => script.getAttribute('src'));
    expect(sources.some((src) => src?.includes('GTM-ABC1234'))).toBe(true);
    expect(sources.some((src) => src?.includes('facebook'))).toBe(false);
    expect(tracking.attribution().adsConsent).toBe(false);
  });

  it('garde la source de la visite et ignore les événements sans accord', () => {
    window.history.pushState({}, '', '/?utm_source=facebook&utm_campaign=noel');
    const http = TestBed.inject(HttpTestingController);
    const tracking = TestBed.inject(Tracking);
    tracking.start();
    http.expectOne('/api/v1/public/tracking').flush({});
    tracking.event('purchase', { value: 75000 }, 'purchase-1');
    expect((window.dataLayer ?? []).length).toBe(0);
    expect(tracking.attribution()).toEqual({
      utmSource: 'facebook',
      utmCampaign: 'noel',
      adsConsent: false,
    });
    window.history.pushState({}, '', '/');
  });

  it('envoie add_to_wishlist et generate_lead au Pixel avec l’event_id fourni, pour la déduplication (MKT-10, MKT-11)', () => {
    const http = TestBed.inject(HttpTestingController);
    const consent = TestBed.inject(Consent);
    const tracking = TestBed.inject(Tracking);
    const fbq = vi.fn();
    (window as { fbq?: unknown }).fbq = fbq;
    tracking.start();
    http
      .expectOne('/api/v1/public/tracking')
      .flush({ google: { gtmId: 'GTM-ABC1234' }, meta: { pixelId: '123' } });
    consent.save({ analytics: true, ads: true });
    TestBed.tick();

    tracking.event('add_to_wishlist', { listing_id: 'L1' }, 'wishlist-L1');
    tracking.event('generate_lead', { listing_id: 'L1', lead_type: 'offer' }, 'lead-O1');

    expect(fbq).toHaveBeenCalledWith('track', 'AddToWishlist', {}, { eventID: 'wishlist-L1' });
    expect(fbq).toHaveBeenCalledWith('track', 'Lead', {}, { eventID: 'lead-O1' });
    // MKT-10 : le serveur reçoit le même event_id, une fois pour chacun.
    const wishlist = http.expectOne(
      (r) => r.url === '/api/v1/me/tracking/events' && r.body.kind === 'WISHLIST',
    );
    expect(wishlist.request.body).toEqual({
      kind: 'WISHLIST',
      eventId: 'wishlist-L1',
      adsConsent: true,
    });
    const lead = http.expectOne(
      (r) => r.url === '/api/v1/me/tracking/events' && r.body.kind === 'LEAD',
    );
    expect(lead.request.body.eventId).toBe('lead-O1');
    const pushed = (window.dataLayer ?? []) as { event?: string }[];
    expect(pushed.some((entry) => entry.event === 'add_to_wishlist')).toBe(true);
    expect(pushed.some((entry) => entry.event === 'generate_lead')).toBe(true);
  });

  it('n’envoie rien au serveur sans accord de la publicité (MKT-10, 15.6)', () => {
    const http = TestBed.inject(HttpTestingController);
    const consent = TestBed.inject(Consent);
    const tracking = TestBed.inject(Tracking);
    tracking.start();
    http.expectOne('/api/v1/public/tracking').flush({});
    consent.save({ analytics: true, ads: false });
    TestBed.tick();

    tracking.event('add_to_wishlist', { listing_id: 'L1' }, 'wishlist-L1');
    tracking.event('generate_lead', { listing_id: 'L1' }, 'lead-O1');

    http.expectNone('/api/v1/me/tracking/events');
  });
});
