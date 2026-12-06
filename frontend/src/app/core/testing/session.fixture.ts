import { Me, MeRolesEnum, Session } from '../../api';

export const CLIENT: Me = {
  id: 'user-1',
  firstName: 'Awa',
  lastName: 'Diop',
  phone: '+221771234567',
  emailVerified: false,
  roles: [MeRolesEnum.Client],
  mustChangePassword: false,
  locale: 'fr',
};

export function sessionOf(user: Partial<Me> = {}, token = 'jeton'): Session {
  return { accessToken: token, expiresAt: '2026-12-05T10:15:00Z', user: { ...CLIENT, ...user } };
}
