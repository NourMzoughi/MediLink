import { Component, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { HttpErrorResponse } from '@angular/common/http';
import { forkJoin, of } from 'rxjs';
import { catchError } from 'rxjs/operators';
import { apiError } from '../../auth/api-error';
import { AuthService } from '../../auth/auth.service';
import {
  AnalyseStocks, BloodDonationService, Campagne, CampagneInput, Don, DonInput, Eligibilite, GroupeSanguin,
  Progression, StatutCampagne, StatutDon, TypeCampagne
} from '../../services/blood-donation.service';

const TYPES: Record<TypeCampagne, string> = {
  DON_DE_SANG: 'Don de sang', VACCINATION: 'Vaccination', DEPISTAGE: 'Dépistage', SENSIBILISATION: 'Sensibilisation'
};
const STATUTS_CAMPAGNE: Record<StatutCampagne, string> = {
  PLANIFIEE: 'Planifiée', EN_COURS: 'En cours', TERMINEE: 'Terminée', ANNULEE: 'Annulée'
};
const STATUTS_DON: Record<StatutDon, string> = {
  PLANIFIE: 'Planifié', EFFECTUE: 'Effectué', ANNULE: 'Annulé', REJETE: 'Rejeté'
};
const GROUPES: Record<GroupeSanguin, string> = {
  A_POSITIF: 'A+', A_NEGATIF: 'A−', B_POSITIF: 'B+', B_NEGATIF: 'B−',
  AB_POSITIF: 'AB+', AB_NEGATIF: 'AB−', O_POSITIF: 'O+', O_NEGATIF: 'O−'
};

/** Message métier renvoyé par blood-donation-service (GlobalExceptionHandler), sinon message générique. */
function erreur(error: unknown): string {
  if (error instanceof HttpErrorResponse && error.status === 400) {
    const body = error.error;
    if (body?.details && typeof body.details === 'object') return Object.values(body.details).join(' · ');
    if (typeof body?.message === 'string') return body.message;
  }
  if (error instanceof HttpErrorResponse && error.status === 503 && typeof error.error?.message === 'string') return error.error.message;
  return apiError(error);
}

const today = (offset = 0) => {
  const d = new Date(); d.setDate(d.getDate() + offset);
  return d.toISOString().slice(0, 10);
};

@Component({
  selector: 'app-blood-donation',
  standalone: true,
  imports: [CommonModule, FormsModule],
  template: `
  <div class="page-wrapper">
    <div class="page-header">
      <div>
        <h1 class="page-title">🩸 Don de Sang</h1>
        <p class="page-subtitle">Microservice Blood Donation Service · Campagnes, dons et donneurs</p>
      </div>
      <div class="header-actions">
        <button class="btn btn-outline" (click)="charger()">↻ Actualiser</button>
        <button *ngIf="admin" class="btn btn-primary" (click)="nouvelleCampagne()">＋ Nouvelle campagne</button>
      </div>
    </div>

    <div class="alert alert-success" *ngIf="succes" role="status" style="position:fixed;top:20px;right:20px;z-index:1000;max-width:420px;box-shadow:0 8px 24px rgba(15,23,42,.18);cursor:pointer" (click)="succes=''">✔ {{ succes }}</div>
    <div class="alert alert-error" *ngIf="erreurMsg" role="alert" style="position:fixed;top:20px;right:20px;z-index:1000;max-width:420px;box-shadow:0 8px 24px rgba(15,23,42,.18);cursor:pointer" (click)="erreurMsg=''">✖ {{ erreurMsg }}</div>

    <!-- Indicateurs -->
    <div class="kpi-grid">
      <div class="kpi-card"><div class="kpi-icon icon-rose">🩸</div>
        <div><div class="kpi-value">{{ campagnesDonDeSang }}</div><div class="kpi-label">Campagnes de don de sang</div></div></div>
      <div class="kpi-card"><div class="kpi-icon icon-mint">▶</div>
        <div><div class="kpi-value">{{ campagnesEnCours }}</div><div class="kpi-label">Campagnes en cours</div></div></div>
      <div class="kpi-card" *ngIf="canReadDons"><div class="kpi-icon icon-blue">✔</div>
        <div><div class="kpi-value">{{ totalDons }}</div><div class="kpi-label">Dons effectués</div></div></div>
      <div class="kpi-card"><div class="kpi-icon icon-purple">🐇</div>
        <div><div class="kpi-value">{{ campagnesRabbit }}</div><div class="kpi-label">Créées par RabbitMQ (Event)</div></div></div>
    </div>

    <!-- Formulaire campagne -->
    <div class="card" id="form-campagne" *ngIf="admin && formCampagneOuvert" style="margin-bottom:20px">
      <h2 style="font-size:1.08rem;font-weight:800;margin-bottom:14px">{{ editionId ? 'Modifier la campagne #' + editionId : 'Nouvelle campagne' }}</h2>
      <form (ngSubmit)="enregistrerCampagne()" #fc="ngForm"
            style="display:grid;grid-template-columns:repeat(auto-fit,minmax(200px,1fr));gap:12px">
        <label class="field-label">Titre<input class="input-control" name="titre" [(ngModel)]="formCampagne.titre" required></label>
        <label class="field-label">Type
          <select class="input-control" name="type" [(ngModel)]="formCampagne.type">
            <option *ngFor="let t of typeKeys" [value]="t">{{ types[t] }}</option>
          </select></label>
        <label class="field-label">Lieu<input class="input-control" name="lieu" [(ngModel)]="formCampagne.lieu" required></label>
        <label class="field-label">Date de début<input class="input-control" type="date" name="dateDebut" [(ngModel)]="formCampagne.dateDebut" required></label>
        <label class="field-label">Date de fin<input class="input-control" type="date" name="dateFin" [(ngModel)]="formCampagne.dateFin" required></label>
        <label class="field-label">Objectif (nombre de dons)<input class="input-control" type="number" min="1" name="objectifDons" [(ngModel)]="formCampagne.objectifDons"></label>
        <label class="field-label" style="grid-column:1/-1">Description<textarea class="input-control" rows="2" name="description" [(ngModel)]="formCampagne.description"></textarea></label>
        <div style="grid-column:1/-1;display:flex;gap:8px">
          <button class="btn btn-primary" type="submit" [disabled]="fc.invalid || occupe">{{ editionId ? 'Enregistrer' : 'Créer' }}</button>
          <button class="btn btn-outline" type="button" (click)="formCampagneOuvert=false">Annuler</button>
        </div>
      </form>
    </div>

    <!-- Liste des campagnes -->
    <div class="card" style="margin-bottom:20px">
      <h2 style="font-size:1.08rem;font-weight:800;margin-bottom:14px">Campagnes</h2>
      <p *ngIf="chargement">Chargement…</p>
      <div class="table-wrap" *ngIf="!chargement">
        <table class="modern-table">
          <thead><tr><th>Titre</th><th>Type</th><th>Lieu</th><th>Période</th><th>Statut</th><th>Progression</th><th>Source</th><th>Actions</th></tr></thead>
          <tbody>
            <tr *ngFor="let c of campagnes" [style.background]="selection?.id === c.id ? '#eef4ff' : null" (click)="selectionner(c)">
              <td><strong>{{ c.titre }}</strong></td>
              <td>{{ types[c.type] }}</td>
              <td>{{ c.lieu }}</td>
              <td>{{ c.dateDebut | date:'dd/MM/yyyy' }} → {{ c.dateFin | date:'dd/MM/yyyy' }}</td>
              <td><span class="badge" [ngClass]="badgeCampagne(c.statut)">{{ statutsCampagne[c.statut] }}</span></td>
              <td>
                <ng-container *ngIf="progressions[c.id] as p">
                  <ng-container *ngIf="p.objectifDons; else sansObjectif">
                    <div style="background:#eef2f7;border-radius:6px;height:8px;width:110px">
                      <div [style.width.%]="min(p.pourcentage || 0, 100)" style="background:#e11d48;height:8px;border-radius:6px"></div>
                    </div>
                    <small>{{ p.donsEffectues }}/{{ p.objectifDons }} ({{ p.pourcentage }} %)</small>
                  </ng-container>
                  <ng-template #sansObjectif><small>{{ p.donsEffectues }} don(s)</small></ng-template>
                </ng-container>
              </td>
              <td><span *ngIf="c.sourceEventId" class="badge badge-confirmed" title="Créée automatiquement via RabbitMQ">Événement #{{ c.sourceEventId }}</span>
                  <span *ngIf="!c.sourceEventId" class="badge badge-neutral">Manuelle</span></td>
              <td (click)="$event.stopPropagation()" style="white-space:nowrap">
                <ng-container *ngIf="admin">
                <select class="input-control" style="width:auto;display:inline-block;padding:4px 8px" [ngModel]="c.statut"
                        (ngModelChange)="changerStatutCampagne(c, $event)" [name]="'st' + c.id" title="Changer le statut">
                  <option *ngFor="let s of statutCampagneKeys" [value]="s">{{ statutsCampagne[s] }}</option>
                </select>
                <button class="btn btn-sm btn-outline" (click)="modifierCampagne(c)" title="Modifier">✎</button>
                <button class="btn btn-sm btn-soft-rose" (click)="supprimerCampagne(c)" title="Supprimer">🗑</button>
                </ng-container>
                <button *ngIf="canReadDons && !admin" class="btn btn-sm btn-outline" (click)="selectionner(c)">Consulter les dons</button>
              </td>
            </tr>
            <tr *ngIf="!campagnes.length"><td colspan="8">Aucune campagne.</td></tr>
          </tbody>
        </table>
      </div>
      <p *ngIf="canReadDons" style="font-size:.8rem;color:#64748b;margin-top:8px">Cliquez sur une campagne pour consulter ses dons.</p>
    </div>

    <!-- Dons de la campagne sélectionnée -->
    <div class="card" *ngIf="selection && canReadDons" style="margin-bottom:20px">
      <h2 style="font-size:1.08rem;font-weight:800;margin-bottom:4px">Dons · {{ selection.titre }}</h2>
      <p style="font-size:.85rem;color:#64748b;margin-bottom:14px">{{ types[selection.type] }} · {{ statutsCampagne[selection.statut] }}</p>

      <form *ngIf="admin" (ngSubmit)="enregistrerDon()" #fd="ngForm" style="display:flex;gap:12px;flex-wrap:wrap;align-items:flex-end;margin-bottom:16px">
        <label class="field-label">ID du donneur<input class="input-control" type="number" min="1" name="donneurId" [(ngModel)]="formDon.donneurId" required style="width:140px"></label>
        <label class="field-label">Groupe sanguin
          <select class="input-control" name="groupe" [(ngModel)]="formDon.groupeSanguin" style="width:120px">
            <option *ngFor="let g of groupeKeys" [value]="g">{{ groupes[g] }}</option>
          </select></label>
        <label class="field-label">Quantité (ml, 100–650)<input class="input-control" type="number" min="100" max="650" name="quantite" [(ngModel)]="formDon.quantiteMl" style="width:160px"></label>
        <button class="btn btn-primary" type="submit" [disabled]="fd.invalid || occupe">＋ Enregistrer le don</button>
      </form>

      <div class="table-wrap">
        <table class="modern-table">
          <thead><tr><th>#</th><th>Donneur</th><th>Groupe</th><th>Quantité</th><th>Date</th><th>Statut</th><th>Actions</th></tr></thead>
          <tbody>
            <tr *ngFor="let d of dons">
              <td>{{ d.id }}</td>
              <td><a href="" (click)="$event.preventDefault(); verifier(d.donneurId!)">Donneur #{{ d.donneurId }}</a></td>
              <td><strong>{{ groupes[d.groupeSanguin] }}</strong></td>
              <td>{{ d.quantiteMl ? d.quantiteMl + ' ml' : '—' }}</td>
              <td>{{ d.dateDon | date:'dd/MM/yyyy' }}</td>
              <td><span class="badge" [ngClass]="badgeDon(d.statut)">{{ statutsDon[d.statut] }}</span></td>
              <td style="white-space:nowrap">
                <ng-container *ngIf="admin">
                <button class="btn btn-sm btn-soft-mint" *ngIf="d.statut === 'PLANIFIE'" (click)="changerStatutDon(d, 'EFFECTUE')">✔ Effectué</button>
                <button class="btn btn-sm btn-soft-amber" *ngIf="d.statut === 'PLANIFIE'" (click)="changerStatutDon(d, 'REJETE')">Rejeter</button>
                <button class="btn btn-sm btn-outline" *ngIf="d.statut === 'PLANIFIE'" (click)="changerStatutDon(d, 'ANNULE')">Annuler</button>
                <button class="btn btn-sm btn-soft-rose" (click)="supprimerDon(d)" title="Supprimer">🗑</button>
                </ng-container>
              </td>
            </tr>
            <tr *ngIf="!dons.length"><td colspan="7">Aucun don pour cette campagne.</td></tr>
          </tbody>
        </table>
      </div>
    </div>

    <div *ngIf="canReadDons" style="display:grid;grid-template-columns:repeat(auto-fit,minmax(min(100%,320px),1fr));gap:20px">
      <!-- Éligibilité -->
      <div class="card">
        <h2 style="font-size:1.08rem;font-weight:800;margin-bottom:4px">Éligibilité d'un donneur</h2>
        <p style="font-size:.85rem;color:#64748b;margin-bottom:14px">Règle : 56 jours minimum depuis le dernier don effectué.</p>
        <form (ngSubmit)="verifier(eligibiliteId!)" style="display:flex;gap:8px;align-items:flex-end;margin-bottom:14px">
          <label class="field-label">ID du donneur<input class="input-control" type="number" min="1" name="eid" [(ngModel)]="eligibiliteId" required style="width:140px"></label>
          <button class="btn btn-primary" type="submit" [disabled]="!eligibiliteId">Vérifier</button>
        </form>
        <ng-container *ngIf="eligibilite">
          <div class="alert" [ngClass]="eligibilite.eligible ? 'alert-success' : 'alert-error'">
            <strong>Donneur #{{ eligibilite.donneurId }} : {{ eligibilite.eligible ? 'éligible ✔' : 'non éligible ✖' }}</strong><br>
            <span *ngIf="eligibilite.dernierDon">Dernier don : {{ eligibilite.dernierDon | date:'dd/MM/yyyy' }}<br></span>
            <span *ngIf="eligibilite.prochaineDatePossible">Prochain don possible : {{ eligibilite.prochaineDatePossible | date:'dd/MM/yyyy' }}</span>
            <span *ngIf="eligibilite.message">{{ eligibilite.message }}</span>
          </div>
          <p style="font-size:.85rem;font-weight:700;margin:10px 0 6px">Historique ({{ historique.length }})</p>
          <ul style="padding-left:18px;font-size:.85rem;color:#374151">
            <li *ngFor="let h of historique">{{ h.dateDon | date:'dd/MM/yyyy' }} · {{ groupes[h.groupeSanguin] }} · {{ statutsDon[h.statut] }}</li>
            <li *ngIf="!historique.length">Aucun don.</li>
          </ul>
        </ng-container>
      </div>

      <!-- Statistiques -->
      <div class="card">
        <div style="display:flex;justify-content:space-between;align-items:flex-start;gap:8px;flex-wrap:wrap">
          <div>
            <h2 style="font-size:1.08rem;font-weight:800;margin-bottom:4px">Dons effectués par groupe sanguin</h2>
            <p style="font-size:.85rem;color:#64748b;margin-bottom:14px">Total : {{ totalDons }}</p>
          </div>
          <button class="btn btn-purple" (click)="lancerAnalyse()" [disabled]="analyseEnCours">{{ analyseEnCours ? '⏳ Analyse…' : '✨ Analyse IA' }}</button>
        </div>
        <div *ngFor="let g of groupeKeys" style="display:flex;align-items:center;gap:10px;margin-bottom:8px">
          <strong style="width:36px">{{ groupes[g] }}</strong>
          <div style="flex:1;background:#eef2f7;border-radius:6px;height:14px">
            <div [style.width.%]="maxStat ? (stats[g] || 0) * 100 / maxStat : 0" style="background:#e11d48;height:14px;border-radius:6px"></div>
          </div>
          <span style="width:28px;text-align:right">{{ stats[g] || 0 }}</span>
        </div>
      </div>
    </div>

    <!-- Analyse IA des stocks -->
    <div class="card" *ngIf="analyse" style="margin-top:20px;border-left:4px solid #7c3aed">
      <div style="display:flex;justify-content:space-between;align-items:center;gap:8px;flex-wrap:wrap;margin-bottom:12px">
        <h2 style="font-size:1.08rem;font-weight:800">✨ Analyse IA des stocks</h2>
        <span class="badge" [ngClass]="analyse.moteur === 'regles' ? 'badge-neutral' : 'badge-confirmed'">
          {{ analyse.moteur === 'regles' ? 'Analyse locale par règles métier' : 'Générée par ' + analyse.moteur }} · {{ analyse.genereLe | date:'dd/MM/yyyy HH:mm' }}
        </span>
      </div>
      <div *ngIf="analyse.alertes.length" style="display:flex;flex-wrap:wrap;gap:6px;margin-bottom:12px">
        <span *ngFor="let a of analyse.alertes" class="badge badge-cancelled">⚠ {{ a }}</span>
      </div>
      <div style="white-space:pre-line;font-size:.9rem;line-height:1.55;color:#1f2937">{{ analyse.analyse }}</div>
      <p style="font-size:.8rem;color:#64748b;margin-top:10px">Analyse indicative des dons enregistrés et de la progression des campagnes.</p>
    </div>
  </div>
  `
})
export class BloodDonationComponent implements OnInit {
  readonly types = TYPES;
  readonly statutsCampagne = STATUTS_CAMPAGNE;
  readonly statutsDon = STATUTS_DON;
  readonly groupes = GROUPES;
  readonly typeKeys = Object.keys(TYPES) as TypeCampagne[];
  readonly statutCampagneKeys = Object.keys(STATUTS_CAMPAGNE) as StatutCampagne[];
  readonly groupeKeys = Object.keys(GROUPES) as GroupeSanguin[];
  readonly min = Math.min;

  campagnes: Campagne[] = [];
  progressions: Record<number, Progression> = {};
  stats: Partial<Record<GroupeSanguin, number>> = {};
  selection: Campagne | null = null;
  dons: Don[] = [];
  eligibiliteId: number | null = null;
  eligibilite: Eligibilite | null = null;
  historique: Don[] = [];

  analyse: AnalyseStocks | null = null;
  analyseEnCours = false;

  formCampagneOuvert = false;
  editionId: number | null = null;
  formCampagne: CampagneInput = this.campagneVide();
  formDon: DonInput = { donneurId: null, groupeSanguin: 'O_POSITIF', quantiteMl: 450 };

  chargement = false;
  occupe = false;
  succes = '';
  erreurMsg = '';

  constructor(private api: BloodDonationService, private auth: AuthService) {}

  get admin() { return this.auth.hasRole('ADMIN'); }
  get canReadDons() { return this.auth.hasRole('ADMIN','DOCTOR'); }

  ngOnInit(): void { this.charger(); }

  get campagnesDonDeSang() { return this.campagnes.filter(c => c.type === 'DON_DE_SANG').length; }
  get campagnesEnCours() { return this.campagnes.filter(c => c.statut === 'EN_COURS').length; }
  get campagnesRabbit() { return this.campagnes.filter(c => c.sourceEventId).length; }
  get totalDons() { return Object.values(this.stats).reduce((a, b) => a + (b || 0), 0); }
  get maxStat() { return Math.max(0, ...Object.values(this.stats).map(v => v || 0)); }

  charger(): void {
    this.chargement = true;
    this.api.campagnes().subscribe({
      next: campagnes => {
        this.campagnes = campagnes;
        this.chargement = false;
        this.chargerProgressions();
        if (this.selection) {
          this.selection = campagnes.find(c => c.id === this.selection!.id) || null;
          if (this.selection) this.chargerDons();
        }
      },
      error: e => { this.chargement = false; this.echec(e); }
    });
    if (this.canReadDons) this.api.statistiques().subscribe({ next: s => this.stats = s, error: e => this.echec(e) });
  }

  private chargerProgressions(): void {
    if (!this.campagnes.length) { this.progressions = {}; return; }
    forkJoin(this.campagnes.map(c => this.api.progression(c.id).pipe(catchError(() => of(null)))))
      .subscribe(list => {
        this.progressions = {};
        list.forEach(p => { if (p) this.progressions[p.campagneId] = p; });
      });
  }

  // ----- Campagnes -----
  nouvelleCampagne(): void {
    if (!this.admin) return;
    this.editionId = null;
    this.formCampagne = this.campagneVide();
    this.formCampagneOuvert = true;
    this.allerAuFormulaire();
  }

  modifierCampagne(c: Campagne): void {
    if (!this.admin) return;
    this.editionId = c.id;
    this.formCampagne = { titre: c.titre, description: c.description, type: c.type, lieu: c.lieu,
      dateDebut: c.dateDebut, dateFin: c.dateFin, objectifDons: c.objectifDons };
    this.formCampagneOuvert = true;
    this.allerAuFormulaire();
  }

  enregistrerCampagne(): void {
    if (!this.admin) return;
    this.occupe = true;
    this.api.saveCampagne(this.formCampagne, this.editionId ?? undefined).subscribe({
      next: c => {
        this.ok(this.editionId ? `Campagne « ${c.titre} » modifiée.` : `Campagne « ${c.titre} » créée.`);
        this.formCampagneOuvert = false;
        this.charger();
      },
      error: e => this.echec(e)
    });
  }

  changerStatutCampagne(c: Campagne, statut: StatutCampagne): void {
    if (!this.admin) return;
    this.occupe = true;
    this.api.statutCampagne(c.id, statut).subscribe({
      next: () => { this.ok(`Statut de « ${c.titre} » : ${STATUTS_CAMPAGNE[statut]}.`); this.charger(); },
      error: e => { this.echec(e); this.charger(); }
    });
  }

  supprimerCampagne(c: Campagne): void {
    if (!this.admin) return;
    if (!confirm(`Supprimer la campagne « ${c.titre} » et ses dons ?`)) return;
    this.occupe = true;
    this.api.deleteCampagne(c.id).subscribe({
      next: () => {
        if (this.selection?.id === c.id) this.selection = null;
        this.ok(`Campagne « ${c.titre} » supprimée.`);
        this.charger();
      },
      error: e => this.echec(e)
    });
  }

  selectionner(c: Campagne): void {
    if (!this.canReadDons) return;
    this.selection = c;
    this.chargerDons();
  }

  // ----- Dons -----
  private chargerDons(): void {
    if (!this.selection || !this.canReadDons) return;
    this.api.donsCampagne(this.selection.id).subscribe({ next: d => this.dons = d, error: e => this.echec(e) });
  }

  enregistrerDon(): void {
    if (!this.selection || !this.admin) return;
    this.occupe = true;
    this.api.enregistrerDon(this.selection.id, this.formDon).subscribe({
      next: d => {
        this.ok(`Don #${d.id} enregistré pour le donneur #${d.donneurId}.`);
        this.formDon = { ...this.formDon, donneurId: null };
        this.charger();
      },
      error: e => this.echec(e)
    });
  }

  changerStatutDon(d: Don, statut: StatutDon): void {
    if (!this.admin) return;
    this.occupe = true;
    this.api.statutDon(d.id, statut).subscribe({
      next: () => { this.ok(`Don #${d.id} : ${STATUTS_DON[statut]}.`); this.charger(); },
      error: e => this.echec(e)
    });
  }

  supprimerDon(d: Don): void {
    if (!this.admin) return;
    if (!confirm(`Supprimer le don #${d.id} ?`)) return;
    this.occupe = true;
    this.api.deleteDon(d.id).subscribe({
      next: () => { this.ok(`Don #${d.id} supprimé.`); this.charger(); },
      error: e => this.echec(e)
    });
  }

  // ----- Éligibilité -----
  verifier(donneurId: number): void {
    if (!donneurId || !this.canReadDons) return;
    this.eligibiliteId = donneurId;
    forkJoin({ e: this.api.eligibilite(donneurId), h: this.api.donsDonneur(donneurId) }).subscribe({
      next: ({ e, h }) => { this.eligibilite = e; this.historique = h; },
      error: e => this.echec(e)
    });
  }

  // ----- Analyse IA -----
  lancerAnalyse(): void {
    if (!this.canReadDons) return;
    this.analyseEnCours = true;
    this.api.analyseIa().subscribe({
      next: a => { this.analyse = a; this.analyseEnCours = false; },
      error: e => { this.analyseEnCours = false; this.echec(e); }
    });
  }

  // ----- Affichage -----
  badgeCampagne(s: StatutCampagne): string {
    return { PLANIFIEE: 'badge-pending', EN_COURS: 'badge-confirmed', TERMINEE: 'badge-completed', ANNULEE: 'badge-cancelled' }[s];
  }
  badgeDon(s: StatutDon): string {
    return { PLANIFIE: 'badge-pending', EFFECTUE: 'badge-completed', ANNULE: 'badge-neutral', REJETE: 'badge-cancelled' }[s];
  }

  private campagneVide(): CampagneInput {
    return { titre: '', description: '', type: 'DON_DE_SANG', lieu: '', dateDebut: today(), dateFin: today(14), objectifDons: 20 };
  }
  /** Fait défiler la page jusqu'au formulaire (il s'affiche au-dessus du tableau). */
  private allerAuFormulaire(): void {
    setTimeout(() => document.getElementById('form-campagne')?.scrollIntoView({ behavior: 'smooth', block: 'start' }));
  }
  private timer: ReturnType<typeof setTimeout> | undefined;
  /** Message visible en haut à droite, effacé après 6 secondes. */
  private afficher(): void {
    clearTimeout(this.timer);
    this.timer = setTimeout(() => { this.succes = ''; this.erreurMsg = ''; }, 6000);
  }
  private ok(message: string): void { this.occupe = false; this.erreurMsg = ''; this.succes = message; this.afficher(); }
  private echec(e: unknown): void { this.occupe = false; this.succes = ''; this.erreurMsg = erreur(e); this.afficher(); }
}
