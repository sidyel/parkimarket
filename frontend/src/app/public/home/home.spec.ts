import { TestBed } from '@angular/core/testing';
import { Meta, Title } from '@angular/platform-browser';
import { provideI18n } from '../../core/i18n/provide-i18n';
import { Home } from './home';

describe('Home', () => {
  beforeEach(() => TestBed.configureTestingModule({ providers: [provideI18n()] }));

  it('affiche le titre venant de fr.json (ENF-09)', async () => {
    const fixture = TestBed.createComponent(Home);
    await fixture.whenStable();

    expect(fixture.nativeElement.querySelector('h1').textContent).toContain('La bonne voiture');
  });

  it('définit le titre et la description de la page', () => {
    TestBed.createComponent(Home);

    expect(TestBed.inject(Title).getTitle()).toContain('ParkiMarket');
    expect(TestBed.inject(Meta).getTag('name="description"')?.content).toContain('Sénégal');
  });
});
