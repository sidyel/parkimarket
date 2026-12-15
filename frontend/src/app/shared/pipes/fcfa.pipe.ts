import { Pipe, PipeTransform } from '@angular/core';

/** UX-10 : « 165 000 FCFA », avec des espaces insécables. */
export function fcfa(amount: number): string {
  return `${String(Math.trunc(amount)).replace(/\B(?=(\d{3})+(?!\d))/g, '\u00a0')}\u00a0FCFA`;
}

@Pipe({ name: 'fcfa' })
export class FcfaPipe implements PipeTransform {
  transform(amount: number | null | undefined): string {
    return amount === null || amount === undefined ? '' : fcfa(amount);
  }
}
