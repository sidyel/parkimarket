import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideApi } from '../../api';
import { provideI18n } from '../../core/i18n/provide-i18n';
import { DisputeFile } from './dispute-file';

@Component({ imports: [DisputeFile], template: '<pm-dispute-file reservationId="r1" />' })
class Host {}

describe('Dossier d’un litige (F-ADM-40, F-ADM-41)', () => {
  beforeEach(() =>
    TestBed.configureTestingModule({
      providers: [provideI18n(), provideHttpClient(), provideHttpClientTesting(), provideApi('')],
    }),
  );

  it('montre les deux versions, le désaccord du client et la conversation', () => {
    const http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(Host);
    fixture.detectChanges();
    http.expectOne('/api/v1/admin/reservations/r1/dispute-file').flush({
      disputes: [
        {
          id: 'd1',
          openedBy: 'CLIENT',
          status: 'OUVERT',
          reason: 'Rayure',
          description: 'Rayure à la remise',
          response: 'Elle existait déjà',
          openedAt: '2026-12-18T10:00:00Z',
          debtAmount: 0,
          commissionCredit: 0,
          clientFiles: [],
          parkingFiles: [],
        },
      ],
      inspections: [
        {
          id: 'i1',
          type: 'DEPART',
          mileage: 45200,
          fuelLevel: 6,
          damages: [],
          performedAt: '2026-12-18T09:00:00Z',
          signUntil: '2026-12-19T09:00:00Z',
          signable: false,
          photos: [],
          clientComment: 'La portière était déjà rayée',
          clientPhotos: [],
        },
      ],
      returnFees: [],
    });
    http.expectOne('/api/v1/admin/reservations/r1/conversation').flush({
      conversation: { id: 'c1' },
      contactsHidden: false,
      messages: [
        {
          id: 'm1',
          side: 'CLIENT',
          mine: false,
          body: 'Bonjour',
          read: true,
          createdAt: '2026-12-18T10:00:00Z',
        },
      ],
    });
    fixture.detectChanges();
    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('Rayure à la remise');
    expect(text).toContain('Elle existait déjà');
    expect(text).toContain('La portière était déjà rayée');
    expect(text).toContain('Bonjour');
  });
});
