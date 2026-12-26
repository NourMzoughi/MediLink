import { CommonModule } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { Component, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { firstValueFrom } from 'rxjs';
import { environment } from '../../environments/environment';
import { AuthService } from '../auth/auth.service';
import { apiError } from '../auth/api-error';

interface Discussion {
  id: number;
  title: string;
  content: string;
  categoryName: string;
  createdAt: string;
  commentCount: number;
}

@Component({
  standalone: true,
  imports: [CommonModule, FormsModule],
  template: `
    <div class="page-wrapper">
      <header class="page-header">
        <div><h1 class="page-title">Forum Santé</h1><p class="page-subtitle">Discussions de la communauté MediLink</p></div>
        <div class="header-actions">
          <button class="btn btn-outline" (click)="notifications()" [disabled]="busy">Notifications</button>
          <button class="btn btn-primary" *ngIf="canPublish" (click)="writing = !writing">Nouvelle discussion</button>
        </div>
      </header>
      <p role="alert" *ngIf="error">{{error}}</p>
      <section *ngIf="inbox" class="card">
        <h2>Notifications du forum</h2>
        <p *ngIf="!inbox.length">Aucune notification.</p>
        <p *ngFor="let item of inbox"><strong>{{item.title}}</strong> · {{item.message}}</p>
        <button class="btn btn-outline" (click)="inbox = undefined">Fermer</button>
      </section>
      <form *ngIf="writing && canPublish" class="card" #form="ngForm" (ngSubmit)="publish()">
        <label>Catégorie<select class="input-control" name="category" [(ngModel)]="categoryId" required>
          <option *ngFor="let category of categories" [ngValue]="category.id">{{category.name}}</option>
        </select></label>
        <label>Titre<input class="input-control" name="title" [(ngModel)]="title" required minlength="5" maxlength="200"></label>
        <button type="button" class="btn btn-outline" (click)="draft()" [disabled]="busy || !title.trim()">Proposer un brouillon IA</button>
        <label>Contenu<textarea class="input-control" rows="5" name="content" [(ngModel)]="content" required minlength="10" maxlength="10000"></textarea></label>
        <button class="btn btn-primary" [disabled]="busy || form.invalid">Publier la discussion</button>
      </form>
      <p *ngIf="!posts && !error">Chargement des discussions…</p>
      <p *ngIf="posts?.length === 0 && !error">Aucune discussion publiée.</p>
      <article class="card" *ngFor="let post of posts">
        <p class="page-subtitle">{{post.categoryName}} · {{post.createdAt | date:"dd/MM/yyyy 'à' HH:mm"}}</p>
        <h2>{{post.title}}</h2><p class="body">{{post.content}}</p>
        <button class="btn btn-outline" (click)="open(post)" [disabled]="busy">Réponses ({{post.commentCount}})</button>
        <section *ngIf="selected === post.id">
          <p *ngFor="let comment of comments">{{comment.content}}</p>
          <label>Votre réponse<textarea class="input-control" [(ngModel)]="reply" maxlength="5000"></textarea></label>
          <button class="btn btn-primary" [disabled]="busy || reply.trim().length < 2" (click)="respond(post)">Répondre</button>
        </section>
      </article>
    </div>
  `,
  styles: [`
    .card { margin-bottom:16px; overflow-wrap:anywhere; }
    h2 { margin:8px 0; font-size:1.15rem; }
    p, label { display:block; margin:10px 0; }
    .body { white-space:pre-wrap; }
    [role=alert] { color:#991b1b; }
  `]
})
export class ForumComponent {
  private readonly http = inject(HttpClient);
  private readonly auth = inject(AuthService);
  private readonly base = environment.gateway + '/api/forum';
  readonly canPublish = this.auth.hasRole('ADMIN', 'DOCTOR') || this.auth.forumModerator();
  posts?: Discussion[];
  categories: {id: number; name: string}[] = [];
  inbox?: {title: string; message: string}[];
  comments: {content: string}[] = [];
  selected?: number;
  categoryId?: number;
  writing = false;
  busy = false;
  error = '';
  title = '';
  content = '';
  reply = '';

  ngOnInit() {
    this.run(async () => {
      await this.refresh();
      if (this.canPublish) this.categories = await this.get('/categories');
    });
  }

  private get<T>(path: string) {
    return firstValueFrom(this.http.get<T>(this.base + path));
  }

  private async run(operation: () => Promise<void>) {
    if (this.busy) return;
    this.busy = true;
    this.error = '';
    try { await operation(); }
    catch (error) { this.error = apiError(error); }
    finally { this.busy = false; }
  }

  private async refresh() {
    this.posts = (await this.get<{content: Discussion[]}>('/posts')).content;
  }

  notifications() {
    this.run(async () => { this.inbox = await this.get('/notifications?userId=' + this.auth.profile()!.id); });
  }

  draft() {
    this.run(async () => {
      const status = await this.get<{engine: string}>('/ai/status');
      if (status.engine === 'aucune') {
        this.error = 'Assistant non configuré. Vous pouvez rédiger votre discussion manuellement.';
        return;
      }
      if (!confirm('Envoyer ce titre et sa catégorie au moteur ' + status.engine + ' et remplacer le brouillon ?')) return;
      const body = {keywords: this.title, categoryId: this.categoryId};
      this.content = (await firstValueFrom(this.http.post<{content: string}>(this.base + '/ai/draft', body))).content;
    });
  }

  publish() {
    this.run(async () => {
      const body = {title: this.title, content: this.content, categoryId: this.categoryId, authorId: this.auth.profile()!.id};
      await firstValueFrom(this.http.post(this.base + '/posts', body));
      this.writing = false;
      this.title = this.content = '';
      await this.refresh();
    });
  }

  open(post: Discussion) {
    this.run(async () => {
      this.comments = (await this.get<{content: {content: string}[]}>('/posts/' + post.id + '/comments')).content;
      this.selected = post.id;
      this.reply = '';
    });
  }

  respond(post: Discussion) {
    this.run(async () => {
      const body = {authorId: this.auth.profile()!.id, content: this.reply};
      const comment = await firstValueFrom(this.http.post<{content: string}>(this.base + '/posts/' + post.id + '/comments', body));
      this.comments.push(comment);
      post.commentCount++;
      this.reply = '';
    });
  }
}
