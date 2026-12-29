import { CommonModule } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { Component, OnDestroy, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { firstValueFrom } from 'rxjs';
import { environment } from '../../environments/environment';
import { AuthService } from '../auth/auth.service';
import { apiError } from '../auth/api-error';

/** Commentaire avec le résultat de la modération IA (NLP + Machine Learning). */
interface ForumComment {
  id: number;
  authorId: number;
  content: string;
  moderationStatus?: 'VISIBLE' | 'FLAGGED' | 'APPROVED';
  toxicityScore?: number;
  toxicityLevel?: 'AUCUNE' | 'FAIBLE' | 'MOYENNE' | 'ELEVEE';
  toxicityCategories?: string[];
  warning?: string | null;
}

/** Commentaire dans la file de modération IA (administrateur / modérateur). */
interface ModeratedComment extends ForumComment {
  postId: number;
  postTitle: string;
  createdAt: string;
  flaggedTerms: string[];
  explanation: string;
  engine: string;
}

interface ModerationStats {
  totalComments: number;
  flagged: number;
  approved: number;
  byLevel: Record<string, number>;
  flagThreshold: number;
  llmAvailable: boolean;
  model: Record<string, string | number>;
}

interface ToxicityCheck {
  score: number;
  level: string;
  flagged: boolean;
  categories: string[];
  terms: string[];
  explanation: string;
}

const LEVEL_LABELS: Record<string, string> = { AUCUNE: 'Aucune', FAIBLE: 'Faible', MOYENNE: 'Moyenne', ELEVEE: 'Élevée' };

/** Notification de la boîte du Forum (alimentée par RabbitMQ). */
interface InboxItem {
  id: number;
  type: string;
  audience: 'ALL' | 'USER' | 'STAFF';
  title: string;
  message: string;
  postId?: number | null;
  createdAt: string;
}

const NOTIF_ICONS: Record<string, string> = {
  FORUM_POST_CREATED: '💬', FORUM_REPLY_RECEIVED: '↩️', FORUM_POST_REPORTED: '🚩', FORUM_POST_STATUS_CHANGED: '🔒',
  FORUM_COMMENT_FLAGGED: '🛡️', FORUM_COMMENT_MODERATED: '⚖️', HealthEventPublished: '🩸'
};
const SEEN_KEY = 'medilink.forum.notifications.seen';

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
          <!-- cloche de notifications : le nom accessible reste « Notifications » (tests Playwright de l'équipe) -->
          <button type="button" class="bell" aria-label="Notifications" (click)="inbox ? closeInbox() : notifications()" [disabled]="busy"
                  [title]="unread ? unread + ' nouvelle(s) notification(s)' : 'Notifications'">
            <svg viewBox="0 0 24 24" width="30" height="30" aria-hidden="true" focusable="false">
              <path fill="#0ea5e9" d="M12 2.5a1.6 1.6 0 0 1 1.6 1.6v.6a6.4 6.4 0 0 1 4.8 6.2v4.3l1.9 2.6a.9.9 0 0 1-.7 1.4H4.4a.9.9 0 0 1-.7-1.4l1.9-2.6v-4.3a6.4 6.4 0 0 1 4.8-6.2v-.6A1.6 1.6 0 0 1 12 2.5Z"/>
              <path fill="#0ea5e9" d="M9.3 20.4h5.4a2.7 2.7 0 0 1-5.4 0Z"/>
            </svg>
            <span class="bell-count" *ngIf="unread > 0" aria-hidden="true">{{unread > 9 ? '9+' : unread}}</span>
          </button>
          <button class="btn btn-outline" *ngIf="isStaff" (click)="toggleModeration()" [disabled]="busy">🛡️ Modération IA<span *ngIf="stats?.flagged"> ({{stats?.flagged}})</span></button>
          <button class="btn btn-primary" *ngIf="canPublish" (click)="writing = !writing">Nouvelle discussion</button>
        </div>
      </header>
      <p role="alert" *ngIf="error">{{error}}</p>
      <p class="warning" role="status" *ngIf="warning">{{warning}}</p>

      <!-- Modération IA des commentaires : file des commentaires signalés (ADMIN / MODERATOR) -->
      <section *ngIf="moderationOpen && isStaff" class="card moderation">
        <h2>🛡️ Modération IA des commentaires</h2>
        <p class="page-subtitle">Analyse automatique : NLP (lexique, normalisation des déformations) + modèle de Machine Learning
          (bayésien naïf){{stats?.llmAvailable ? ' + IA générative' : ''}}. Seuil de signalement : {{stats?.flagThreshold}}/100.</p>
        <div class="kpis" *ngIf="stats">
          <span class="kpi"><strong>{{stats.flagged}}</strong> à traiter</span>
          <span class="kpi"><strong>{{stats.approved}}</strong> validés</span>
          <span class="kpi"><strong>{{stats.totalComments}}</strong> commentaires analysés</span>
          <span class="kpi" *ngFor="let l of levelKeys"><strong>{{stats.byLevel[l] || 0}}</strong> toxicité {{levelLabel(l)}}</span>
        </div>
        <p class="page-subtitle" *ngIf="stats">Modèle ML : {{stats.model['exemples']}} exemples, validation croisée {{stats.model['validationCroisee']}} —
          exactitude {{percent(stats.model['accuracy'])}}, précision {{percent(stats.model['precision'])}},
          rappel {{percent(stats.model['recall'])}}, F1 {{percent(stats.model['f1'])}}.</p>

        <p *ngIf="!queue.length">Aucun commentaire signalé. 🎉</p>
        <div class="flagged" *ngFor="let c of queue">
          <div class="flagged-head">
            <span class="badge" [ngClass]="'level-' + c.toxicityLevel">Toxicité {{levelLabel(c.toxicityLevel)}} · {{c.toxicityScore}}/100</span>
            <span class="muted">Utilisateur #{{c.authorId}} · discussion « {{c.postTitle}} » · {{c.createdAt | date:"dd/MM/yyyy HH:mm"}}</span>
          </div>
          <blockquote>{{c.content}}</blockquote>
          <p class="muted">{{(c.toxicityCategories || []).join(' · ')}}<span *ngIf="c.flaggedTerms.length"> — termes : {{c.flaggedTerms.join(', ')}}</span></p>
          <p class="muted small">{{c.explanation}} ({{c.engine}})</p>
          <button class="btn btn-primary" (click)="approve(c)" [disabled]="busy">✔ Valider (publier)</button>
          <button class="btn btn-outline danger" (click)="remove(c)" [disabled]="busy">🗑 Supprimer</button>
        </div>

        <h3>Tester le détecteur</h3>
        <label>Texte à analyser<textarea class="input-control" rows="2" [(ngModel)]="probe" maxlength="2000"></textarea></label>
        <button class="btn btn-outline" (click)="check()" [disabled]="busy || !probe.trim()">Analyser</button>
        <p *ngIf="probeResult" [class.warning]="probeResult.flagged">
          Score {{probeResult.score}}/100 · toxicité {{levelLabel(probeResult.level)}} ·
          {{probeResult.flagged ? 'serait signalé (Flagged)' : 'serait publié'}}
          <span *ngIf="probeResult.categories.length"> · {{probeResult.categories.join(', ')}}</span><br>
          <span class="small">{{probeResult.explanation}}</span>
        </p>
        <button class="btn btn-outline" (click)="moderationOpen = false">Fermer</button>
      </section>
      <section *ngIf="inbox" class="card">
        <h2>Notifications du forum</h2>
        <p class="page-subtitle">Actualisation automatique toutes les 10 secondes (les messages RabbitMQ arrivent en quelques secondes).</p>
        <p *ngIf="!inbox.length">Aucune notification.</p>
        <div class="notif" *ngFor="let item of inbox" [class.notif-new]="isNew(item)">
          <span class="notif-icon">{{icon(item.type)}}</span>
          <div>
            <p><strong>{{item.title}}</strong> · {{item.message}}</p>
            <span class="muted small">{{item.createdAt | date:"dd/MM/yyyy HH:mm:ss"}}<span *ngIf="item.audience === 'STAFF'"> · administrateurs</span><span *ngIf="item.audience === 'USER'"> · pour vous</span></span>
          </div>
        </div>
        <button class="btn btn-outline" (click)="refreshInbox()" [disabled]="busy">Actualiser</button>
        <button class="btn btn-outline" (click)="closeInbox()">Fermer</button>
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
          <div class="comment" *ngFor="let comment of comments" [class.flagged-comment]="comment.moderationStatus === 'FLAGGED'">
            <p>{{comment.content}}</p>
            <span class="badge level-ELEVEE" *ngIf="comment.moderationStatus === 'FLAGGED'">⚠️ Signalé par la modération IA · en attente de validation</span>
            <span class="badge" *ngIf="isStaff && comment.toxicityLevel" [ngClass]="'level-' + comment.toxicityLevel">Toxicité {{levelLabel(comment.toxicityLevel)}} · {{comment.toxicityScore}}/100</span>
            <button class="link danger" *ngIf="isStaff" (click)="removeFromThread(comment)" [disabled]="busy">supprimer</button>
          </div>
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
    .warning { background:#fff7ed; border:1px solid #fdba74; color:#9a3412; padding:10px 12px; border-radius:8px; }
    .comment { border-left:3px solid #e5e7eb; padding:2px 0 2px 10px; margin:8px 0; }
    .comment p { margin:4px 0; }
    .flagged-comment { border-left-color:#f97316; background:#fff7ed; }
    .badge { display:inline-block; font-size:.78rem; font-weight:600; padding:2px 8px; border-radius:999px; margin-right:6px; background:#f3f4f6; }
    .level-AUCUNE { background:#dcfce7; color:#166534; } .level-FAIBLE { background:#fef9c3; color:#854d0e; }
    .level-MOYENNE { background:#ffedd5; color:#9a3412; } .level-ELEVEE { background:#fee2e2; color:#991b1b; }
    .moderation h3 { margin-top:18px; }
    .kpis { display:flex; flex-wrap:wrap; gap:8px; } .kpi { background:#f3f4f6; border-radius:8px; padding:6px 10px; }
    .flagged { border:1px solid #fed7aa; border-radius:10px; padding:10px 12px; margin:12px 0; }
    .flagged-head { display:flex; gap:8px; flex-wrap:wrap; align-items:center; }
    blockquote { margin:8px 0; padding:8px 12px; background:#f9fafb; border-radius:6px; white-space:pre-wrap; }
    .muted { color:#6b7280; } .small { font-size:.82rem; }
    .bell { position:relative; display:inline-flex; align-items:center; justify-content:center; width:46px; height:46px;
            border-radius:12px; border:1px solid #e5e7eb; background:#fff; cursor:pointer; transition:transform .15s; }
    .bell:hover:not(:disabled) { transform:translateY(-1px); box-shadow:0 2px 8px rgba(14,165,233,.25); }
    .bell:disabled { opacity:.6; cursor:default; }
    .bell-count { position:absolute; top:-7px; right:-7px; min-width:22px; height:22px; padding:0 5px; border-radius:999px;
                  background:#e11d2e; color:#fff; font-size:.75rem; font-weight:800; line-height:22px; text-align:center;
                  border:2px solid #fff; box-shadow:0 1px 3px rgba(0,0,0,.25); }
    .notif { display:flex; gap:10px; align-items:flex-start; border-bottom:1px solid #f3f4f6; padding:6px 0; }
    .notif p { margin:2px 0; } .notif-icon { font-size:1.2rem; }
    .notif-new { background:#eff6ff; border-radius:6px; padding-left:6px; }
    .danger { color:#b91c1c; } .link { background:none; border:none; cursor:pointer; font:inherit; font-size:.82rem; text-decoration:underline; }
  `]
})
export class ForumComponent implements OnDestroy {
  private readonly http = inject(HttpClient);
  private readonly auth = inject(AuthService);
  private readonly base = environment.gateway + '/api/forum';
  readonly canPublish = this.auth.hasRole('ADMIN', 'DOCTOR') || this.auth.forumModerator();
  /** Administrateur ou modérateur : accès à la modération IA des commentaires. */
  readonly isStaff = this.auth.hasRole('ADMIN') || this.auth.forumModerator();
  readonly levelKeys = ['MOYENNE', 'ELEVEE'];
  moderationOpen = false;
  queue: ModeratedComment[] = [];
  stats?: ModerationStats;
  probe = '';
  probeResult?: ToxicityCheck;
  warning = '';
  posts?: Discussion[];
  categories: {id: number; name: string}[] = [];
  inbox?: InboxItem[];
  unread = 0;
  private readonly seenKey = SEEN_KEY + ":" + (this.auth.claims()?.sub ?? "unknown");
  private lastSeen = this.readSeen();
  private poll?: ReturnType<typeof setInterval>;
  comments: ForumComment[] = [];
  selected?: number;
  categoryId?: number;
  writing = false;
  busy = false;
  error = '';
  title = '';
  content = '';
  reply = '';

  ngOnInit() {
    // boîte de notifications : vérifiée toutes les 10 s (compteur « nouvelles », liste à jour si ouverte)
    this.poll = setInterval(() => this.refreshInbox(true), 10_000);
    this.refreshInbox(true);
    this.run(async () => {
      await this.refresh();
      if (this.canPublish) this.categories = await this.get('/categories');
      if (this.isStaff) this.stats = await this.get<ModerationStats>('/moderation/comments/stats');
    });
  }

  levelLabel(level?: string | null): string {
    return level ? (LEVEL_LABELS[level] ?? level) : '';
  }

  percent(value: string | number | undefined): string {
    return typeof value === 'number' ? Math.round(value * 100) + ' %' : '—';
  }

  // ---------- modération IA (ADMIN / MODERATOR) ----------
  toggleModeration() {
    if (this.moderationOpen) { this.moderationOpen = false; return; }
    this.run(async () => {
      await this.loadModeration();
      this.moderationOpen = true;
    });
  }

  private async loadModeration() {
    this.queue = (await this.get<{content: ModeratedComment[]}>('/moderation/comments?status=FLAGGED&size=50')).content;
    this.stats = await this.get<ModerationStats>('/moderation/comments/stats');
  }

  approve(c: ModeratedComment) {
    this.run(async () => {
      await firstValueFrom(this.http.patch(this.base + '/moderation/comments/' + c.id + '/approve', {}));
      await this.loadModeration();
      await this.refresh();
    });
  }

  remove(c: ModeratedComment) {
    if (!confirm('Supprimer définitivement ce commentaire ? Son auteur sera notifié.')) return;
    this.run(async () => {
      const reason = (c.toxicityCategories || []).join(', ') || 'Propos inapproprié';
      await firstValueFrom(this.http.delete(this.base + '/moderation/comments/' + c.id, {params: {reason}}));
      await this.loadModeration();
      await this.refresh();
    });
  }

  removeFromThread(c: ForumComment) {
    if (!confirm('Supprimer ce commentaire ? Son auteur sera notifié.')) return;
    this.run(async () => {
      await firstValueFrom(this.http.delete(this.base + '/moderation/comments/' + c.id));
      this.comments = this.comments.filter(x => x.id !== c.id);
      if (this.moderationOpen) await this.loadModeration();
    });
  }

  check() {
    this.run(async () => {
      this.probeResult = await firstValueFrom(this.http.post<ToxicityCheck>(this.base + '/moderation/toxicity/check', {text: this.probe}));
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

  ngOnDestroy() {
    if (this.poll) clearInterval(this.poll);
  }

  notifications() {
    this.run(async () => {
      this.inbox = await this.get<InboxItem[]>('/notifications?size=50&userId=' + this.auth.profile()!.id);
      this.countUnread(this.inbox);
    });
  }

  /** Recharge la boîte sans bloquer l'écran (silent : appel périodique). */
  async refreshInbox(silent = false) {
    const profile = this.auth.profile();
    if (!profile) return;
    try {
      const items = await this.get<InboxItem[]>('/notifications?size=50&userId=' + profile.id);
      if (this.inbox) this.inbox = items;
      this.countUnread(items);
    } catch (error) {
      if (!silent) this.error = apiError(error);
    }
  }

  closeInbox() {
    // tout ce qui a été affiché est considéré comme lu
    const newest = Math.max(this.lastSeen, ...(this.inbox ?? []).map(n => new Date(n.createdAt).getTime()));
    this.lastSeen = newest;
    try { localStorage.setItem(this.seenKey, String(newest)); } catch { /* stockage indisponible */ }
    this.unread = 0;
    this.inbox = undefined;
  }

  isNew(item: InboxItem): boolean {
    return new Date(item.createdAt).getTime() > this.lastSeen;
  }

  icon(type: string): string {
    return NOTIF_ICONS[type] ?? '🔔';
  }

  private countUnread(items: InboxItem[]) {
    this.unread = items.filter(n => this.isNew(n)).length;
  }

  private readSeen(): number {
    try { return Number(localStorage.getItem(this.seenKey) || 0); } catch { return 0; }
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
      this.comments = (await this.get<{content: ForumComment[]}>('/posts/' + post.id + '/comments')).content;
      this.selected = post.id;
      this.reply = '';
    });
  }

  respond(post: Discussion) {
    this.run(async () => {
      const body = {authorId: this.auth.profile()!.id, content: this.reply};
      this.warning = '';
      const comment = await firstValueFrom(this.http.post<ForumComment>(this.base + '/posts/' + post.id + '/comments', body));
      this.comments.push(comment);
      if (comment.moderationStatus === 'FLAGGED') {
        // modération IA : commentaire jugé inapproprié → signalé, avertissement à l'auteur
        this.warning = comment.warning || 'Votre commentaire a été signalé par la modération IA.';
        if (this.isStaff) this.stats = await this.get<ModerationStats>('/moderation/comments/stats');
      } else {
        post.commentCount++;
      }
      this.reply = '';
    });
  }
}
