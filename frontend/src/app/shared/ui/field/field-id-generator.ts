import { Injectable } from '@angular/core';

/** Identifiants uniques par application : identiques au rendu serveur et à l'hydratation. */
@Injectable({ providedIn: 'root' })
export class FieldIdGenerator {
  private count = 0;

  next(): string {
    this.count += 1;
    return `pm-field-${this.count}`;
  }
}
