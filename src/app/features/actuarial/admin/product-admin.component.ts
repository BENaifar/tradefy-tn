import { CommonModule } from '@angular/common';
import { Component, Input, OnInit, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Product } from '../models/actuarial.models';
import { AdminMetricsComponent } from './admin-metrics.component';
import { ActuarialService, messageErreur } from '../services/actuarial.service';

interface ProductRow {
  produit: Product;
  chargementPct: number;
  actif: boolean;
  enregistrement: boolean;
}

@Component({
  selector: 'app-product-admin',
  standalone: true,
  imports: [CommonModule, FormsModule, AdminMetricsComponent],
  templateUrl: './product-admin.component.html',
  styleUrls: ['./product-admin.component.scss'],
})
export class ProductAdminComponent implements OnInit {
  /** The admin console shows the metrics in their own section; the actuarial workspace keeps them here. */
  @Input() showMetrics = true;

  private service = inject(ActuarialService);

  rows: ProductRow[] = [];
  error: string | null = null;
  info: string | null = null;

  ngOnInit(): void {
    this.charger();
  }

  private charger(): void {
    this.service.adminProducts().subscribe({
      next: (produits) => (this.rows = produits.map((p) => this.versLigne(p))),
      error: (e) => (this.error = messageErreur(e)),
    });
  }

  private versLigne(p: Product): ProductRow {
    return {
      produit: p,
      chargementPct: Math.round(p.chargement * 1000) / 10,
      actif: p.actif,
      enregistrement: false,
    };
  }

  invalide(row: ProductRow): boolean {
    return !(row.chargementPct >= 0 && row.chargementPct <= 200);
  }

  enregistrer(row: ProductRow): void {
    if (this.invalide(row)) {
      return;
    }
    row.enregistrement = true;
    this.error = null;
    this.info = null;
    this.service
      .updateProduct(row.produit.id, { chargement: row.chargementPct / 100, actif: row.actif })
      .subscribe({
        next: (p) => {
          const i = this.rows.indexOf(row);
          this.rows[i] = this.versLigne(p);
          this.info = `Product “${p.nom}” updated (loading ${row.chargementPct}%).`;
        },
        error: (e) => {
          row.enregistrement = false;
          this.error = messageErreur(e);
        },
      });
  }
}
