import { definePreset } from '@primeuix/themes';
import Aura from '@primeuix/themes/aura';

/**
 * Thème PrimeNG construit sur les variables de tokens.css (UX-03) : aucune couleur n'est écrite ici.
 * Océan est la couleur primaire ; la charte n'a pas de thème sombre.
 */
const ocean = {
  50: 'var(--ocean-soft)',
  100: 'var(--ocean-soft)',
  200: 'var(--ocean-soft)',
  300: 'var(--ocean)',
  400: 'var(--ocean)',
  500: 'var(--ocean)',
  600: 'var(--ocean)',
  700: 'var(--ocean-strong)',
  800: 'var(--ocean-strong)',
  900: 'var(--ocean-strong)',
  950: 'var(--ocean-strong)',
};

const neutral = {
  0: 'var(--surface-raised)',
  50: 'var(--surface)',
  100: 'var(--surface-sand)',
  200: 'var(--line)',
  300: 'var(--line)',
  400: 'var(--line-strong)',
  500: 'var(--ink-muted)',
  600: 'var(--ink-muted)',
  700: 'var(--ink)',
  800: 'var(--ink)',
  900: 'var(--ink)',
  950: 'var(--ink)',
};

export const ParkiPreset = definePreset(Aura, {
  primitive: {
    borderRadius: {
      none: '0',
      xs: 'var(--radius-sm)',
      sm: 'var(--radius-sm)',
      md: 'var(--radius-sm)',
      lg: 'var(--radius-md)',
      xl: 'var(--radius-lg)',
    },
  },
  semantic: {
    primary: ocean,
    focusRing: { width: '2px', style: 'solid', color: 'var(--focus)', offset: '2px' },
    formField: { paddingX: '14px', borderRadius: 'var(--radius-sm)' },
    content: { borderRadius: 'var(--radius-md)' },
    colorScheme: {
      light: {
        surface: neutral,
        primary: {
          color: 'var(--ocean)',
          contrastColor: 'var(--ink-inverse)',
          hoverColor: 'var(--ocean-strong)',
          activeColor: 'var(--ocean-strong)',
        },
        highlight: {
          background: 'var(--ocean-soft)',
          focusBackground: 'var(--ocean-soft)',
          color: 'var(--ocean)',
          focusColor: 'var(--ocean-strong)',
        },
        text: {
          color: 'var(--ink)',
          hoverColor: 'var(--ink)',
          mutedColor: 'var(--ink-muted)',
          hoverMutedColor: 'var(--ink-muted)',
        },
        content: {
          background: 'var(--surface-raised)',
          hoverBackground: 'var(--surface-sand)',
          borderColor: 'var(--line)',
          color: 'var(--ink)',
          hoverColor: 'var(--ink)',
        },
        formField: {
          background: 'var(--surface-raised)',
          borderColor: 'var(--line-strong)',
          hoverBorderColor: 'var(--ocean)',
          focusBorderColor: 'var(--ocean)',
          invalidBorderColor: 'var(--danger)',
          color: 'var(--ink)',
          placeholderColor: 'var(--ink-muted)',
        },
      },
    },
  },
});
