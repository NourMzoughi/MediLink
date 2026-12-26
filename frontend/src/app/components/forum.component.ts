import { apiError } from '../auth/api-error';
import { environment } from '../../environments/environment';
import { AsyncPipe, DatePipe, NgFor, NgIf } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { Component, inject } from '@angular/core';
import { catchError, of } from 'rxjs';

@Component({
  standalone: true,
  imports: [AsyncPipe, DatePipe, NgFor, NgIf],
  template: `
    <div class="page-wrapper"><header class="page-header"><div><h1 class="page-title">Forum Santé</h1><p class="page-subtitle">Discussions de la communauté MediLink</p></div></header>
    <section *ngIf="page$ | async as page; else loading">
      <p role="alert" *ngIf="error">{{ error }}</p>
      <p *ngIf="!error && !page.content.length">Aucune discussion publiée.</p>
      <article class="card discussion" *ngFor="let post of page.content">
        <p class="page-subtitle">{{post.categoryName}} · {{post.createdAt | date:"dd/MM/yyyy 'à' HH:mm"}}</p>
        <h2>{{ post.title }}</h2>
        <p>{{ post.content }}</p>
        <p class="page-subtitle">{{post.commentCount}} commentaire(s)</p>
      </article>
    </section>
    <ng-template #loading>Chargement des discussions…</ng-template></div>
  `,
  styles: [`.discussion { margin-bottom:16px; overflow-wrap:anywhere; } .discussion h2 { margin:8px 0; font-size:1.15rem; } .discussion p { margin-bottom:8px; }`]
})
export class ForumComponent {
  error = '';
  readonly page$ = inject(HttpClient).get<{ content: { title: string; content: string; categoryName: string; createdAt: string; commentCount: number }[] }>(
    environment.gateway + '/api/forum/posts'
  ).pipe(catchError(error => {
    this.error = apiError(error);
    return of({ content: [] });
  }));
}
