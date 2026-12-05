import { ParkiPreset } from './parki-preset';

describe('ParkiPreset', () => {
  const semantic = ParkiPreset.semantic as {
    primary: unknown;
    colorScheme: { light: { surface: unknown; primary: unknown } };
  };

  it('utilise océan comme couleur primaire (UX-03)', () => {
    expect(JSON.stringify(semantic)).toContain('"color":"var(--ocean)"');
  });

  it('ne contient aucune couleur écrite en dur dans la palette primaire et les surfaces (UX-03)', () => {
    const { light } = semantic.colorScheme;
    const overridden = JSON.stringify([semantic.primary, light.surface, light.primary]);

    expect(overridden).not.toMatch(/#[0-9a-f]{3,8}\b|\{(emerald|slate|zinc)\./i);
  });
});
