import { AsyncPipe, NgFor, NgIf } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { Component, inject } from '@angular/core';
import { catchError, of } from 'rxjs';

@Component({
  standalone: true,
  imports: [AsyncPipe, NgFor, NgIf],
  template: `
    <h1>Forum Santé</h1>
    <section *ngIf="page$ | async as page; else loading">
      <p *ngIf="error">{{ error }}</p>
      <p *ngIf="!error && !page.content.length">Aucune discussion publiée.</p>
      <article *ngFor="let post of page.content">
        <h2>{{ post.title }}</h2>
        <p>{{ post.content }}</p>
      </article>
    </section>
    <ng-template #loading>Chargement des discussions…</ng-template>
  `
})
export class ForumComponent {
  error = '';
  readonly page$ = inject(HttpClient).get<{ content: { title: string; content: string }[] }>(
    'http://localhost:9000/api/forum/posts'
  ).pipe(catchError(() => {
    this.error = 'Impossible de charger les discussions du forum.';
    return of({ content: [] });
  }));
}
