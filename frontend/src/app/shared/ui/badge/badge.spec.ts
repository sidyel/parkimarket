import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { LucideShieldCheck } from '@lucide/angular';
import { Badge } from './badge';

@Component({
  imports: [Badge, LucideShieldCheck],
  template: `
    <pm-badge variant="verified">
      <svg lucideShieldCheck class="pm-ico"></svg> Établissement vérifié
    </pm-badge>
    <pm-badge>Avec chauffeur</pm-badge>
  `,
})
class Host {}

describe('Badge', () => {
  it('applique la variante et affiche l’icône avec son mot (UX-09)', async () => {
    const fixture = TestBed.createComponent(Host);
    await fixture.whenStable();
    const [verified, neutral] = fixture.nativeElement.querySelectorAll('pm-badge');

    expect(verified.classList).toContain('pm-badge--verified');
    expect(verified.querySelector('svg').getAttribute('aria-hidden')).toBe('true');
    expect(verified.textContent).toContain('Établissement vérifié');
    expect(neutral.classList).toContain('pm-badge--neutral');
  });
});
