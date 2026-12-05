import { Component, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Field } from './field';
import { FieldControl } from './field-control';

@Component({
  imports: [Field, FieldControl],
  template: `
    <pm-field label="Prix par jour" hint="Montant en francs CFA." suffix="FCFA" [error]="error()">
      <input pmInput />
    </pm-field>
    <pm-field label="Ville"><input pmInput /></pm-field>
  `,
})
class Host {
  readonly error = signal<string | null>(null);
}

describe('Field', () => {
  async function render() {
    const fixture = TestBed.createComponent(Host);
    await fixture.whenStable();
    const [price, city] = fixture.nativeElement.querySelectorAll('pm-field') as HTMLElement[];
    return { fixture, price, city };
  }

  it('relie le libellé et l’aide au champ, avec un identifiant unique (ENF-06)', async () => {
    const { price, city } = await render();
    const input = price.querySelector('input')!;

    expect(price.querySelector('label')!.htmlFor).toBe(input.id);
    expect(price.querySelector('.pm-field__hint')!.id).toBe(input.getAttribute('aria-describedby'));
    expect(price.querySelector('.pm-input-group__suffix')!.textContent).toBe('FCFA');
    expect(city.querySelector('input')!.id).not.toBe(input.id);
    expect(city.querySelector('input')!.hasAttribute('aria-describedby')).toBe(false);
  });

  it('remplace l’aide par l’erreur et marque le champ invalide', async () => {
    const { fixture, price } = await render();

    fixture.componentInstance.error.set('Saisissez un prix.');
    await fixture.whenStable();
    const input = price.querySelector('input')!;

    expect(price.classList).toContain('pm-field--error');
    expect(input.getAttribute('aria-invalid')).toBe('true');
    expect(price.querySelector('.pm-field__hint')).toBeNull();
    expect(price.querySelector('.pm-field__error')!.textContent).toContain('Saisissez un prix.');
    expect(price.querySelector('.pm-field__error')!.id).toBe(
      input.getAttribute('aria-describedby'),
    );
  });
});
