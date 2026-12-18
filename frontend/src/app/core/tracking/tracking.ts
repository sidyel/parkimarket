import { DOCUMENT, isPlatformBrowser } from '@angular/common';
import { Injectable, Injector, PLATFORM_ID, effect, inject } from '@angular/core';
import {
  MarketingEventRequestKindEnum,
  MeTrackingService,
  PublicTrackingService,
  TrackingConfig,
} from '../../api';
import { Consent } from './consent';

type Params = Record<string, unknown>;

interface PendingEvent {
  readonly name: string;
  readonly params: Params;
  readonly eventId?: string;
}

declare global {
  interface Window {
    dataLayer?: unknown[];
    fbq?: ((...args: unknown[]) => void) & { queue?: unknown[][]; loaded?: boolean };
  }
}

/** Événements du cahier (MKT-02) et leur nom chez Meta (MKT-11). */
const META_NAMES: Record<string, string> = {
  search: 'Search',
  view_item: 'ViewContent',
  add_to_wishlist: 'AddToWishlist',
  begin_checkout: 'InitiateCheckout',
  purchase: 'Purchase',
  generate_lead: 'Lead',
  sign_up: 'CompleteRegistration',
};

const UTM_KEY = 'pm.utm';

/**
 * Mesure Google et Meta (MKT-01, MKT-02, MKT-10, MKT-11). Identifiants lus depuis l'API (saisis par
 * l'administrateur), balises chargées seulement si le drapeau est actif ET si le visiteur a accepté. Jamais côté
 * serveur. Les événements Pixel portent l'`event_id` que l'API Conversions utilise, pour éviter les doublons.
 */
@Injectable({ providedIn: 'root' })
export class Tracking {
  private readonly isBrowser = isPlatformBrowser(inject(PLATFORM_ID));
  private readonly document = inject(DOCUMENT);
  private readonly api = inject(PublicTrackingService);
  private readonly serverEvents = inject(MeTrackingService);
  private readonly consent = inject(Consent);
  private readonly injector = inject(Injector);

  private config: TrackingConfig | null = null;
  private googleLoaded = false;
  private metaLoaded = false;
  private readonly queue: PendingEvent[] = [];

  /** À appeler une fois au démarrage du navigateur. */
  start(): void {
    if (!this.isBrowser) {
      return;
    }
    this.captureUtm();
    this.api.getTrackingConfig().subscribe({
      next: (config) => {
        this.config = config;
        this.load();
      },
      error: () => undefined,
    });
    effect(
      () => {
        this.consent.choice();
        this.load();
      },
      { injector: this.injector },
    );
  }

  /** MKT-05 : la source et la campagne de la visite, gardées jusqu'à la réservation. */
  attribution(): { utmSource?: string; utmCampaign?: string; adsConsent: boolean } {
    let utm: { source?: string; campaign?: string } = {};
    if (this.isBrowser) {
      try {
        utm = JSON.parse(localStorage.getItem(UTM_KEY) ?? '{}') as typeof utm;
      } catch {
        utm = {};
      }
    }
    return {
      utmSource: utm.source,
      utmCampaign: utm.campaign,
      adsConsent: this.consent.choice()?.ads ?? false,
    };
  }

  /** Envoie un événement aux balises chargées ; sans accord ou sans balise, il est simplement ignoré. */
  event(name: string, params: Params = {}, eventId?: string): void {
    if (!this.isBrowser) {
      return;
    }
    const consent = this.consent.choice();
    if (!consent || (!consent.analytics && !consent.ads)) {
      return;
    }
    this.queue.push({ name, params, eventId });
    this.flush();
    this.reportToServer(name, eventId, consent.ads);
  }

  /**
   * MKT-10 : l'API Conversions reçoit AddToWishlist et Lead avec le même `event_id` que le Pixel, seulement si la
   * publicité est acceptée. Un échec est sans conséquence pour le visiteur.
   */
  private reportToServer(name: string, eventId: string | undefined, ads: boolean): void {
    const kind =
      name === 'add_to_wishlist'
        ? MarketingEventRequestKindEnum.Wishlist
        : name === 'generate_lead'
          ? MarketingEventRequestKindEnum.Lead
          : null;
    if (!ads || !eventId || !kind) {
      return;
    }
    this.serverEvents.recordMarketingEvent({ kind, eventId, adsConsent: true }).subscribe({
      error: () => undefined,
    });
  }

  private captureUtm(): void {
    const query = new URLSearchParams(window.location.search);
    const source = query.get('utm_source');
    const campaign = query.get('utm_campaign');
    if (source || campaign) {
      localStorage.setItem(
        UTM_KEY,
        JSON.stringify({ source: source ?? undefined, campaign: campaign ?? undefined }),
      );
    }
  }

  private load(): void {
    const consent = this.consent.choice();
    if (!this.config || !consent) {
      return;
    }
    const google = this.config.google;
    if (google && consent.analytics && !this.googleLoaded) {
      this.googleLoaded = true;
      this.loadGoogle(google.gtmId, google.ga4Id, consent.ads);
    }
    const meta = this.config.meta;
    if (meta && consent.ads && !this.metaLoaded) {
      this.metaLoaded = true;
      this.loadMeta(meta.pixelId);
    }
    this.flush();
  }

  private flush(): void {
    const consent = this.consent.choice();
    while (this.queue.length) {
      const item = this.queue.shift()!;
      if (this.googleLoaded && consent?.analytics) {
        window.dataLayer?.push({ event: item.name, ...item.params });
      }
      const metaName = META_NAMES[item.name];
      if (this.metaLoaded && consent?.ads && metaName && window.fbq) {
        window.fbq('track', metaName, this.metaData(item.params), { eventID: item.eventId });
      }
    }
  }

  private metaData(params: Params): Params {
    const data: Params = {};
    if (typeof params['value'] === 'number') {
      data['value'] = params['value'];
      data['currency'] = params['currency'] ?? 'XOF';
    }
    if (typeof params['search_term'] === 'string') {
      data['search_string'] = params['search_term'];
    }
    return data;
  }

  /** Consent Mode : refusé par défaut, puis mis à jour avec le choix réel avant le premier envoi. */
  private loadGoogle(gtmId: string | undefined, ga4Id: string | undefined, ads: boolean): void {
    const layer = (window.dataLayer ??= []);
    const gtag = (...args: unknown[]): void => {
      layer.push(args);
    };
    gtag('consent', 'default', {
      analytics_storage: 'denied',
      ad_storage: 'denied',
      ad_user_data: 'denied',
      ad_personalization: 'denied',
    });
    gtag('consent', 'update', {
      analytics_storage: 'granted',
      ad_storage: ads ? 'granted' : 'denied',
      ad_user_data: ads ? 'granted' : 'denied',
      ad_personalization: ads ? 'granted' : 'denied',
    });
    if (gtmId) {
      layer.push({ 'gtm.start': Date.now(), event: 'gtm.js' });
      this.script(`https://www.googletagmanager.com/gtm.js?id=${encodeURIComponent(gtmId)}`);
    } else if (ga4Id) {
      gtag('js', new Date());
      gtag('config', ga4Id);
      this.script(`https://www.googletagmanager.com/gtag/js?id=${encodeURIComponent(ga4Id)}`);
    }
  }

  private loadMeta(pixelId: string): void {
    if (!window.fbq) {
      const fbq = ((...args: unknown[]) => {
        fbq.queue!.push(args);
      }) as NonNullable<Window['fbq']>;
      fbq.queue = [];
      fbq.loaded = true;
      window.fbq = fbq;
      this.script('https://connect.facebook.net/en_US/fbevents.js');
    }
    window.fbq('init', pixelId);
    window.fbq('track', 'PageView');
  }

  private script(src: string): void {
    const element = this.document.createElement('script');
    element.async = true;
    element.src = src;
    this.document.head.appendChild(element);
  }
}
