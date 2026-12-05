import { EnvironmentProviders, makeEnvironmentProviders } from '@angular/core';
import { provideLucideConfig } from '@lucide/angular';
import { providePrimeNG } from 'primeng/config';
import { ParkiPreset } from './parki-preset';

export function provideTheme(): EnvironmentProviders {
  return makeEnvironmentProviders([
    providePrimeNG({
      ripple: false,
      theme: {
        preset: ParkiPreset,
        options: {
          darkModeSelector: false,
          // Les classes de la charte restent prioritaires sur celles de la bibliothèque.
          cssLayer: { name: 'primeng', order: 'primeng' },
        },
      },
    }),
    // Icônes Lucide : trait 1,75 et 20 px (UX-09).
    provideLucideConfig({ strokeWidth: 1.75, size: 20 }),
  ]);
}
