import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Button } from './button';

@Component({
  imports: [Button],
  template: `
    <button pmButton type="button" class="extra">Enregistrer</button>
    <a pmButton variant="accent" size="lg" block href="/">Réserver ce véhicule</a>
  `,
})
class Host {}

describe('Button', () => {
  async function render(): Promise<HTMLElement> {
    const fixture = TestBed.createComponent(Host);
    await fixture.whenStable();
    return fixture.nativeElement;
  }

  it('applique la variante principale par défaut et garde les classes de l’appelant', async () => {
    const button = (await render()).querySelector('button')!;

    expect([...button.classList].sort()).toEqual(['extra', 'pm-btn', 'pm-btn--primary']);
    expect(button.textContent).toContain('Enregistrer');
  });

  it('applique variante, taille et pleine largeur sur un lien', async () => {
    const link = (await render()).querySelector('a')!;

    expect(link.classList).toContain('pm-btn--accent');
    expect(link.classList).toContain('pm-btn--lg');
    expect(link.classList).toContain('pm-btn--block');
  });
});
