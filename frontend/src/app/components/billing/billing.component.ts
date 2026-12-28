import { CommonModule } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { Component, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { firstValueFrom } from 'rxjs';
import { environment } from '../../../environments/environment';
import { AuthService } from '../../auth/auth.service';
import { apiError } from '../../auth/api-error';

interface Line { description: string; quantity: number; unitPrice: number; }
interface Invoice {
  id: number; invoiceNumber: string; patientId: number; consultationId?: number;
  totalAmount: number; status: string; issueDate: string; dueDate: string;
}
interface Payment {
  id: number; invoice: Invoice; amount: number; status: string; method: string;
  paymentDate: string; transactionReference: string;
}
interface Risk { invoiceNumber: string; score: number; level: string; reasons: string[]; }

@Component({
  standalone: true,
  imports: [CommonModule, FormsModule],
  template: `
    <div class="page-wrapper">
      <header class="page-header"><div><h1 class="page-title">Facturation</h1><p class="page-subtitle">Factures et paiements fictifs MediLink</p></div>
        <button *ngIf="admin" class="btn btn-primary" (click)="newInvoice()" [disabled]="busy">Nouvelle facture</button></header>
      <p role="alert" class="error" *ngIf="error">{{error}}</p><p role="status" *ngIf="success">{{success}}</p>
      <p *ngIf="loading">Chargement…</p>
      <form *ngIf="draft && admin" class="card form-grid" (ngSubmit)="saveInvoice()" #f="ngForm">
        <h2>{{editing ? 'Modifier la facture' : 'Créer une facture'}}</h2>
        <label>Numéro<input class="input-control" name="number" [(ngModel)]="draft.invoiceNumber" required pattern="[A-Za-z0-9_-]{1,64}"></label>
        <label>Patient<select class="input-control" name="patient" [(ngModel)]="draft.patientId" required>
          <option *ngFor="let p of patients" [ngValue]="p.id">{{p.firstName}} {{p.lastName}} (#{{p.id}})</option></select></label>
        <label>Consultation (facultatif)<input type="number" min="1" class="input-control" name="consultation" [(ngModel)]="draft.consultationId"></label>
        <label>Émission<input type="date" class="input-control" name="issued" [(ngModel)]="draft.issueDate" required></label>
        <label>Échéance<input type="date" class="input-control" name="due" [(ngModel)]="draft.dueDate" required></label>
        <label>Statut<select class="input-control" name="status" [(ngModel)]="draft.status"><option *ngFor="let s of editableStatuses" [value]="s">{{label(s)}}</option></select></label>
        <h3>Lignes de facture</h3>
        <div class="line" *ngFor="let line of lines; index as i">
          <input class="input-control" [name]="'description'+i" aria-label="Description" placeholder="Description" [(ngModel)]="line.description" required>
          <input class="input-control" type="number" min="1" [name]="'quantity'+i" aria-label="Quantité" [(ngModel)]="line.quantity" required>
          <input class="input-control" type="number" min="0.01" step="0.01" [name]="'price'+i" aria-label="Prix unitaire" [(ngModel)]="line.unitPrice" required>
          <button type="button" class="btn btn-outline" (click)="lines.splice(i,1)">Retirer</button>
        </div>
        <button type="button" class="btn btn-outline" (click)="lines.push({description:'',quantity:1,unitPrice:0})">Ajouter une ligne</button>
        <label>Montant total (TND)<input class="input-control" name="total" type="number" min="0.01" step="0.01" [ngModel]="lines.length ? lineTotal : draft.totalAmount" (ngModelChange)="draft.totalAmount=$event" [readonly]="lines.length>0" required></label>
        <div class="actions"><button class="btn btn-primary" [disabled]="busy || f.invalid">Enregistrer la facture</button><button type="button" class="btn btn-outline" (click)="draft=undefined">Annuler</button></div>
      </form>
      <section class="card">
        <div class="actions"><h2>Factures</h2><input class="input-control filter" placeholder="Rechercher une facture" [(ngModel)]="search">
          <select class="input-control filter" [(ngModel)]="filter"><option value="">Tous les statuts</option><option *ngFor="let s of statuses" [value]="s">{{label(s)}}</option></select></div>
        <p *ngIf="!loading && !visibleInvoices.length">Aucune facture.</p>
        <article class="row-card" *ngFor="let invoice of visibleInvoices">
          <div><strong>{{invoice.invoiceNumber}}</strong><p>Patient #{{invoice.patientId}} · {{invoice.issueDate | date:'dd/MM/yyyy'}} · échéance {{invoice.dueDate | date:'dd/MM/yyyy'}}</p></div>
          <span class="badge" [attr.data-status]="invoice.status">{{label(invoice.status)}}</span><strong>{{invoice.totalAmount | number:'1.2-2'}} TND</strong>
          <div class="actions"><button class="btn btn-outline" [disabled]="busy" (click)="details(invoice)">Détails</button><button class="btn btn-outline" [disabled]="busy" (click)="pdf(invoice)">PDF</button>
            <button *ngIf="admin" class="btn btn-outline" [disabled]="busy" (click)="edit(invoice)">Modifier</button>
            <button *ngIf="admin" class="btn btn-outline" [disabled]="busy" (click)="remove(invoice)">Supprimer</button></div>
        </article>
      </section>
      <section class="card" *ngIf="selected as invoice"><h2>Facture {{invoice.invoiceNumber}}</h2>
        <p *ngIf="!selectedLines.length">Aucune ligne détaillée.</p><p *ngFor="let line of selectedLines">{{line.description}} · {{line.quantity}} × {{line.unitPrice | number:'1.2-2'}} TND</p>
        <p *ngIf="risk">Risque indicatif : {{risk.score}}/100 ({{risk.level}})</p><p *ngFor="let reason of risk?.reasons">{{reason}}</p>
        <button *ngIf="admin" class="btn btn-outline" [disabled]="busy" (click)="assessment(invoice)">Évaluer le risque</button>
        <form *ngIf="admin" (ngSubmit)="pay(invoice)" #payForm="ngForm" class="form-grid"><h3>Paiement fictif</h3>
          <label>Montant (TND)<input class="input-control" type="number" min="0.01" step="0.01" name="amount" [(ngModel)]="paymentAmount" required></label>
          <label>Mode<select class="input-control" name="method" [(ngModel)]="paymentMethod"><option value="CASH">Espèces</option><option value="BANK_TRANSFER">Virement</option><option value="CARD">Carte</option></select></label>
          <label>Référence<input class="input-control" name="reference" [(ngModel)]="reference" pattern="[A-Za-z0-9_-]{1,80}" required></label>
          <button class="btn btn-primary" [disabled]="busy || payForm.invalid || invoice.status==='PAID'">Enregistrer le paiement</button>
        </form>
      </section>
      <section class="card" *ngIf="admin"><h2>Historique des paiements</h2><p *ngIf="!payments.length">Aucun paiement.</p>
        <article class="row-card" *ngFor="let p of payments"><strong>{{p.invoice.invoiceNumber}}</strong><span>{{p.transactionReference}}</span><span>{{p.amount | number:'1.2-2'}} TND</span><span>{{label(p.status)}}</span><span>{{p.paymentDate | date:'dd/MM/yyyy'}}</span></article>
        <h3>Assistant local de facturation</h3><form class="actions" (ngSubmit)="ask()"><input class="input-control filter" name="question" [(ngModel)]="question" placeholder="Combien de factures ?"><button class="btn btn-outline" [disabled]="busy || !question.trim()">Demander</button></form>
        <p>{{reply}}</p></section>
    </div>`,
  styles: [`
    .card{margin-bottom:16px;padding:18px}.row-card,.actions,.line{display:flex;align-items:center;gap:12px;flex-wrap:wrap}
    .row-card{border-top:1px solid var(--border);padding:12px 0;justify-content:space-between}.row-card p{margin:4px 0}
    .form-grid{display:grid;gap:12px;grid-template-columns:repeat(auto-fit,minmax(min(220px,100%),1fr))}
    .form-grid h2,.form-grid h3,.form-grid .line,.form-grid .actions{grid-column:1/-1}
    .line input{flex:1;min-width:90px}.filter{max-width:260px}.error{color:#991b1b}
    .badge{background:#e5e7eb;color:#374151;padding:5px 10px;border-radius:20px}
    .badge[data-status=PAID]{background:#d1fae5;color:#065f46}.badge[data-status=PENDING]{background:#ffedd5;color:#9a3412}
    .badge[data-status=OVERDUE],.badge[data-status=CANCELLED]{background:#fee2e2;color:#991b1b}
  `]
})
export class BillingComponent {
  private readonly http=inject(HttpClient);
  private readonly auth=inject(AuthService);
  private readonly base=environment.gateway+'/api';
  readonly admin=this.auth.hasRole('ADMIN');
  statuses=['DRAFT','PENDING','PAID','OVERDUE','CANCELLED'];
  editableStatuses=this.statuses.filter(s=>s!=='PAID');
  invoices:Invoice[]=[]; payments:Payment[]=[]; patients:{id:number;firstName:string;lastName:string}[]=[];
  draft?:Omit<Invoice,'id'>; editing?:number; lines:Line[]=[]; selected?:Invoice; selectedLines:Line[]=[];
  risk?:Risk; loading=true; busy=false; error=''; success=''; search=''; filter='';
  paymentAmount=0; paymentMethod='CASH'; reference=''; question=''; reply='';
  ngOnInit(){this.run(async()=>{await this.load();if(this.admin)this.patients=(await this.get<any[]>('/users')).filter(p=>p.role==='PATIENT'&&p.status==='ACTIVE');this.loading=false;});}
  get visibleInvoices(){return this.invoices.filter(i=>(!this.filter||i.status===this.filter)&&i.invoiceNumber.toLowerCase().includes(this.search.toLowerCase()));}
  get lineTotal(){return Math.round(this.lines.reduce((s,l)=>s+l.quantity*l.unitPrice,0)*100)/100;}
  label(status:string){return ({DRAFT:'Brouillon',PENDING:'En attente',PAID:'Payée',OVERDUE:'En retard',CANCELLED:'Annulée',COMPLETED:'Effectué',FAILED:'Échoué',REFUNDED:'Remboursé'} as Record<string,string>)[status]||status;}
  private get<T>(path:string){return firstValueFrom(this.http.get<T>(this.base+path));}
  private async run(operation:()=>Promise<void>){if(this.busy)return;this.busy=true;this.error=this.success='';try{await operation();}catch(e){this.error=apiError(e);}finally{this.busy=false;this.loading=false;}}
  private async load(){this.invoices=await this.get<Invoice[]>('/invoices');if(this.admin)this.payments=await this.get<Payment[]>('/payments');if(this.selected)this.selected=this.invoices.find(i=>i.id===this.selected?.id);}
  newInvoice(){this.editing=undefined;this.lines=[];const today=new Date().toISOString().slice(0,10);this.draft={invoiceNumber:'',patientId:this.patients[0]?.id ?? 0,totalAmount:0,status:'PENDING',issueDate:today,dueDate:today};}
  edit(i:Invoice){this.run(async()=>{this.lines=await this.get<Line[]>('/invoices/'+i.id+'/items');this.editing=i.id;this.draft={...i};});}
  saveInvoice(){this.run(async()=>{if(!this.draft)return;const body={...this.draft,totalAmount:this.lines.length?this.lineTotal:this.draft.totalAmount,items:this.lines};const path=this.base+'/invoices'+(this.editing?'/'+this.editing:'');await firstValueFrom(this.editing?this.http.put(path,body):this.http.post(path,body));this.draft=undefined;await this.load();this.success='Facture enregistrée.';});}
  details(i:Invoice){this.run(async()=>{this.selected=await this.get<Invoice>('/invoices/'+i.id);this.selectedLines=await this.get<Line[]>('/invoices/'+i.id+'/items');this.risk=undefined;});}
  remove(i:Invoice){if(confirm('Supprimer cette facture ?'))this.run(async()=>{await firstValueFrom(this.http.delete(this.base+'/invoices/'+i.id));await this.load();});}
  pdf(i:Invoice){this.run(async()=>{const blob=await firstValueFrom(this.http.get(this.base+'/invoices/'+i.id+'/pdf',{responseType:'blob'}));const url=URL.createObjectURL(blob);const a=document.createElement('a');a.href=url;a.download='facture-'+i.invoiceNumber+'.pdf';a.click();URL.revokeObjectURL(url);});}
  assessment(i:Invoice){this.run(async()=>{this.risk=await this.get<Risk>('/risk/invoices/'+i.id);});}
  pay(i:Invoice){if(confirm('Confirmer ce paiement fictif ?'))this.run(async()=>{await firstValueFrom(this.http.post(this.base+'/payments',{invoice:{id:i.id},amount:this.paymentAmount,method:this.paymentMethod,status:'COMPLETED',transactionReference:this.reference}));this.reference='';await this.load();this.success='Paiement fictif enregistré.';});}
  ask(){this.run(async()=>{this.reply=(await firstValueFrom(this.http.post<{reply:string}>(this.base+'/chat',{message:this.question}))).reply;});}
}
