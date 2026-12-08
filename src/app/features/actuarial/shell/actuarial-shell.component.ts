import { Component, OnInit, ViewEncapsulation, inject } from '@angular/core';
import { AuthService } from '../../../core/services/auth.service';

@Component({
  selector: 'app-actuarial-shell',
  templateUrl: './actuarial-shell.component.html',
  // Styles globaux limités à la racine .actuarial : les pages du module les partagent sans les dupliquer.
  encapsulation: ViewEncapsulation.None,
  styleUrls: [
    './actuarial-shell.component.scss',
    '../styles/base.scss',
    '../styles/controls.scss',
    '../styles/data.scss',
    '../styles/tables.scss',
    '../styles/visuals.scss',
    '../styles/help.scss',
  ],
})
export class ActuarialShellComponent implements OnInit {
  private auth = inject(AuthService);

  isAdmin = false;

  ngOnInit(): void {
    // Affichage du lien seulement : l'accès réel est contrôlé par AdminGuard et par le backend.
    this.isAdmin = this.auth.currentUserValue?.role === 'ROLE_ADMIN';
  }
}
