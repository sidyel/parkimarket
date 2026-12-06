export * from './auth.service';
import { AuthService } from './auth.service';
export * from './features.service';
import { FeaturesService } from './features.service';
export * from './me.service';
import { MeService } from './me.service';
export * from './registration.service';
import { RegistrationService } from './registration.service';
export const APIS = [AuthService, FeaturesService, MeService, RegistrationService];
