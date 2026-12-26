import { Component, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { AuthService } from './auth.service';

@Component({
  standalone: true,
  imports: [CommonModule, RouterLink],
  template: `
    <div class="page-wrapper">
      <section class="card">
        <h1 class="page-title">{{ forbidden ? '403 — Accès interdit' : 'Connexion MediLink' }}</h1>
        <p class="page-subtitle">{{ message }}</p>
        <div class="header-actions" style="margin-top:20px">
          <button *ngIf="!auth.authenticated()" class="btn btn-primary" (click)="auth.login()">Se connecter</button>
          <a *ngIf="auth.role()" class="btn btn-primary" routerLink="/events">Retour aux événements</a>
          <button *ngIf="auth.authenticated()" class="btn btn-outline" (click)="auth.logout()">Se déconnecter</button>
        </div>
      </section>
    </div>
  `
})
export class SessionComponent {
  readonly auth = inject(AuthService);
  private readonly route = inject(ActivatedRoute);
  readonly forbidden = this.route.snapshot.data['forbidden'];
  get message(): string {
    return this.auth.issue() || (this.route.snapshot.queryParamMap.has('expired')
      ? 'Votre session a expiré. Connectez-vous à nouveau.'
      : this.forbidden ? 'Votre profil ne dispose pas des permissions nécessaires.' : 'Votre session est fermée.');
  }
}
