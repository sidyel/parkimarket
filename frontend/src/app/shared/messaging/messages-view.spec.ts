import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { of } from 'rxjs';
import { ChatMessageSideEnum, ConversationThread, provideApi } from '../../api';
import { provideI18n } from '../../core/i18n/provide-i18n';
import { MessagesView } from './messages-view';
import { MessagingGateway } from './messaging-gateway';

const thread = (hidden: boolean): ConversationThread => ({
  conversation: { id: 'c1', parkingId: 'p1', title: 'Parc Fann', preview: '', unread: 0 },
  contactsHidden: hidden,
  whatsappUrl: hidden ? undefined : 'https://wa.me/221770000000?text=Bonjour',
  messages: [
    {
      id: 'm1',
      side: ChatMessageSideEnum.Client,
      mine: true,
      body: '<b>Appelez</b> le 77 ••• •• ••',
      listing: { id: 'l1', title: 'Hiace 2020' },
      read: false,
      createdAt: '2026-12-17T10:00:00Z',
    },
    {
      id: 'm2',
      side: ChatMessageSideEnum.Staff,
      mine: false,
      body: 'Bonjour',
      read: true,
      createdAt: '2026-12-17T10:05:00Z',
    },
  ],
});

let current: MessagingGateway;

@Component({
  imports: [MessagesView],
  template: '<pm-messages-view [gateway]="gateway" basePath="/mes-messages" />',
})
class Host {
  gateway = current;
}

/** F-CLI-52, SEC-09 : le fil affiche le texte brut, l'étiquette de l'annonce et la phrase sur les coordonnées. */
describe('Messagerie (F-CLI-52)', () => {
  async function open(hidden: boolean) {
    current = {
      list: () =>
        of({
          unread: 1,
          items: [{ id: 'c1', parkingId: 'p1', title: 'Parc Fann', preview: 'Bonjour', unread: 1 }],
        }),
      get: () => of(thread(hidden)),
      send: () => of(thread(hidden)),
      attachment: () => of(new Blob()),
    };
    TestBed.configureTestingModule({
      providers: [
        provideI18n(),
        provideHttpClient(),
        provideHttpClientTesting(),
        provideApi(''),
        provideRouter([
          { path: 'mes-messages/:id', component: Host },
          { path: 'mes-messages', component: Host },
        ]),
      ],
    });
    const harness = await RouterTestingHarness.create();
    await harness.navigateByUrl('/mes-messages/c1', Host);
    harness.detectChanges();
    await harness.fixture.whenStable();
    harness.detectChanges();
    return harness.routeNativeElement as HTMLElement;
  }

  it('montre la liste avec ses non-lus', async () => {
    const element = await open(true);
    expect(element.querySelector('[data-unread]')?.textContent).toContain('1');
  });

  it('ne propose WhatsApp qu’une fois les coordonnées débloquées (MKT-14, option C)', async () => {
    expect((await open(true)).querySelector('[data-whatsapp]')).toBeNull();
    TestBed.resetTestingModule();
    const element = await open(false);
    expect(element.querySelector('[data-whatsapp]')?.getAttribute('href')).toContain(
      'https://wa.me/',
    );
  });

  it('affiche le texte brut, l’étiquette de l’annonce et la phrase sur les coordonnées masquées', async () => {
    const element = await open(true);
    const bubble = element.querySelector('[data-message=mine]')!;
    expect(bubble.textContent).toContain('<b>Appelez</b> le 77 ••• •• ••');
    expect(bubble.querySelector('b')).toBeNull();
    expect(bubble.textContent).toContain('Hiace 2020');
    expect(element.querySelector('[data-contacts-hidden]')).not.toBeNull();
  });

  it('n’affiche pas la phrase une fois les coordonnées ouvertes', async () => {
    const element = await open(false);
    expect(element.querySelector('[data-contacts-hidden]')).toBeNull();
  });

  it('n’envoie rien tant que le message est vide', async () => {
    const element = await open(true);
    expect(element.querySelector<HTMLButtonElement>('[data-send]')!.disabled).toBe(true);
  });

  it('propose « Signaler » sur un message reçu, jamais sur les siens (F-CLI-53)', async () => {
    const element = await open(true);
    expect(element.querySelectorAll('[data-message="mine"] [data-report-open]').length).toBe(0);
    expect(element.querySelectorAll('[data-message="theirs"] [data-report-open]').length).toBe(1);
  });
});
