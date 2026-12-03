import { Pipe, PipeTransform } from '@angular/core';

/** Formate un nombre à la française : 18 680 856,50. Usage : {{ valeur | fr:2 }} */
@Pipe({ name: 'fr' })
export class FrNumberPipe implements PipeTransform {
  transform(value: number | null | undefined, digits = 0): string {
    if (value === null || value === undefined || Number.isNaN(value)) {
      return '—';
    }
    return new Intl.NumberFormat('fr-FR', {
      minimumFractionDigits: digits,
      maximumFractionDigits: digits,
    }).format(value);
  }
}
