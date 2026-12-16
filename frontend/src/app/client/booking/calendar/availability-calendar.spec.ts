import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideApi } from '../../../api';
import { provideI18n } from '../../../core/i18n/provide-i18n';
import { AvailabilityCalendar } from './availability-calendar';

describe('Calendrier des disponibilités (F-CLI-20)', () => {
  beforeEach(() => {
    vi.useFakeTimers({ toFake: ['Date'] });
    vi.setSystemTime(new Date('2027-01-10T09:00:00Z'));
    TestBed.configureTestingModule({
      providers: [provideI18n(), provideHttpClient(), provideHttpClientTesting(), provideApi('')],
    });
  });

  afterEach(() => vi.useRealTimers());

  function render(start = '', end = '') {
    const fixture = TestBed.createComponent(AvailabilityCalendar);
    fixture.componentRef.setInput('listingId', 'l1');
    fixture.componentRef.setInput('start', start);
    fixture.componentRef.setInput('end', end);
    const ranges: { start: string; end: string }[] = [];
    fixture.componentInstance.rangeChange.subscribe((range) => ranges.push(range));
    fixture.detectChanges();
    TestBed.inject(HttpTestingController)
      .expectOne((request) => request.url === '/api/v1/public/listings/l1/availability')
      .flush({ unavailable: [{ start: '2027-01-19T10:00:00Z', end: '2027-01-22T10:00:00Z' }] });
    fixture.detectChanges();
    const day = (date: string) =>
      (fixture.nativeElement as HTMLElement).querySelector<HTMLButtonElement>(
        `[data-date="${date}"]`,
      )!;
    return { day, ranges };
  }

  it('grise les jours entièrement pris, signale les jours pris en partie, ferme les jours passés', () => {
    const { day } = render();
    expect(day('2027-01-18').dataset['state']).toBe('free');
    expect(day('2027-01-19').dataset['state']).toBe('partial');
    expect(day('2027-01-19').disabled).toBe(false);
    expect(day('2027-01-20').dataset['state']).toBe('blocked');
    expect(day('2027-01-20').disabled).toBe(true);
    expect(day('2027-01-21').disabled).toBe(true);
    expect(day('2027-01-22').dataset['state']).toBe('partial');
    expect(day('2027-01-09').disabled).toBe(true);
  });

  it('le premier clic donne le début, le second la fin', () => {
    const first = render();
    first.day('2027-01-12').click();
    expect(first.ranges).toEqual([{ start: '2027-01-12T08:00', end: '' }]);
    const second = render('2027-01-12T09:30');
    second.day('2027-01-15').click();
    expect(second.ranges).toEqual([{ start: '2027-01-12T09:30', end: '2027-01-15T09:30' }]);
  });

  it('une fin au-delà d’une période prise recommence la sélection', () => {
    const { day, ranges } = render('2027-01-15T08:00');
    day('2027-01-25').click();
    expect(ranges).toEqual([{ start: '2027-01-25T08:00', end: '' }]);
  });
});
