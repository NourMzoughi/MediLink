import { CommonModule } from '@angular/common';
import { Component, EventEmitter, Input, OnChanges, OnDestroy, Output } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule } from '@angular/forms';
import { debounceTime, distinctUntilChanged, Subscription } from 'rxjs';
import { cleanFilters, defaults, EventTab, SearchFilters } from './advanced-search';
import { eventTypes, statusLabels } from './event-labels';

@Component({
  selector: 'app-event-search', standalone: true, imports: [CommonModule, ReactiveFormsModule],
  template: `
    <form class="search-card" [formGroup]="form" (ngSubmit)="emit()">
      <div class="search-main">
        <label *ngIf="tab==='events'||tab==='missions'" class="search-field"><span aria-hidden="true">⌕</span><input aria-label="Rechercher" placeholder="Rechercher…" formControlName="keyword"></label>
        <label>Statut<select formControlName="status" aria-label="Filtrer par statut"><option value="">Tous les statuts</option><option *ngFor="let s of statuses" [value]="s">{{statusLabels[s]}}</option></select></label>
        <label *ngIf="tab==='events'">Type<select formControlName="type" aria-label="Filtrer par type"><option value="">Tous les types</option><option *ngFor="let type of types" [value]="type">{{eventTypes[type]}}</option></select></label>
        <label>Tri<select formControlName="sort" aria-label="Trier par"><option *ngFor="let sort of sorts" [value]="sort.field">{{sort.label}}</option></select></label>
        <div class="search-actions">
          <button type="button" class="btn btn-outline" (click)="expanded=!expanded" [attr.aria-expanded]="expanded">Filtres avancés</button>
          <button class="btn btn-primary" type="submit">Rechercher</button>
          <button class="btn btn-outline" type="button" (click)="reset()">Réinitialiser</button>
        </div>
      </div>
      <div class="advanced" *ngIf="expanded">
        <label *ngIf="tab==='events'">Ville<input formControlName="city" placeholder="Ex. Tunis"></label>
        <label>Date de début<input type="date" formControlName="startDate"></label><label>Date de fin<input type="date" formControlName="endDate"></label>
        <ng-container *ngIf="tab==='events'||tab==='missions'">
          <label>Capacité minimale<input type="number" min="0" formControlName="minCapacity"></label>
          <label>Capacité maximale<input type="number" min="0" formControlName="maxCapacity"></label>
          <label>Places<select formControlName="available"><option value="">Toutes</option><option value="true">Disponibles</option><option value="false">Complet</option></select></label>
          <label>Période<select formControlName="period"><option value="">Toutes</option><option value="upcoming">À venir</option><option value="past">Passés</option></select></label>
        </ng-container>
        <label *ngIf="tab==='missions'||tab==='registrations'">Événement (ID)<input type="number" min="1" formControlName="eventId"></label>
        <label *ngIf="tab==='applications'">Mission (ID)<input type="number" min="1" formControlName="missionId"></label>
        <label *ngIf="admin&&(tab==='registrations'||tab==='applications')">Profil (ID)<input type="number" min="1" formControlName="userId"></label>
      </div>
    </form>`,
  styles:[`
    .search-card{padding:16px;border:1px solid var(--border);background:var(--surface,#fff);border-radius:14px;margin-bottom:14px}
    .search-main,.advanced{display:flex;align-items:end;gap:10px;flex-wrap:wrap}.advanced{margin-top:14px;padding-top:14px;border-top:1px solid var(--border)}
    label{display:flex;flex-direction:column;gap:5px;font-size:.78rem;font-weight:600;min-width:110px;flex:1}
    input,select{border:1px solid var(--border,#dbe3ec);padding:9px;border-radius:8px;background:white;min-width:0;width:100%;color:#26364a}
    .search-field{display:flex;flex-direction:row;align-items:center;min-width:min(100%,200px);flex:2}.search-field span{font-size:24px;color:var(--primary)}
    button{white-space:nowrap}.search-main>label{flex:1 1 135px;min-width:135px}
    .search-main>.search-field{flex:2 1 200px;min-width:min(100%,200px)}
    .search-actions{display:flex;gap:10px;flex-wrap:wrap;justify-content:flex-end;margin-left:auto}
    @media(max-width:700px){.search-main>.search-field{flex-basis:100%}.search-actions{width:100%;justify-content:flex-start}.search-actions button{flex:1}}
  `]
})
export class SearchToolbarComponent implements OnChanges,OnDestroy {
  @Input() tab: EventTab='events';
  @Input() filters: SearchFilters={};
  @Input() admin=false;
  @Output() changed=new EventEmitter<SearchFilters>();
  expanded=false;
  readonly types=Object.keys(eventTypes);
  readonly eventTypes=eventTypes; readonly statusLabels=statusLabels;
  readonly form=new FormGroup({
    keyword:new FormControl(''),status:new FormControl(''),type:new FormControl(''),city:new FormControl(''),
    startDate:new FormControl(''),endDate:new FormControl(''),minCapacity:new FormControl<number|null>(null),
    maxCapacity:new FormControl<number|null>(null),available:new FormControl(''),period:new FormControl(''),
    eventId:new FormControl<number|null>(null),missionId:new FormControl<number|null>(null),userId:new FormControl<number|null>(null),
    sort:new FormControl('')
  });
  private readonly listener: Subscription=this.form.valueChanges.pipe(debounceTime(350),distinctUntilChanged((a,b)=>JSON.stringify(a)===JSON.stringify(b))).subscribe(()=>this.emit());
  get statuses(){return this.tab==='registrations'?['PENDING','CONFIRMED','CANCELLED']:this.tab==='applications'?['PENDING','ACCEPTED','REJECTED','CANCELLED']:['DRAFT','PUBLISHED','CANCELLED','COMPLETED'];}
  get sorts(){
    const fields: Record<string,string> = this.tab==='events'?{startDate:'Date',title:'Titre',city:'Ville',capacity:'Capacité',status:'Statut'}:
      this.tab==='missions'?{startTime:'Date',title:'Titre',requiredVolunteers:'Places'}:
      this.tab==='registrations'?{registeredAt:'Date',status:'Statut',eventId:'Événement'}:{appliedAt:'Date',status:'Statut',missionId:'Mission'};
    return Object.entries(fields).flatMap(([field,label])=>[{field:field+',desc',label:label+' ↓'},{field:field+',asc',label:label+' ↑'}]);
  }
  ngOnChanges(){
    const f=this.filters;
    this.form.reset({keyword:f.keyword||'',status:f.status||'',type:f.type||'',city:f.city||'',startDate:f.startDate||'',endDate:f.endDate||'',
      minCapacity:f.minCapacity==null?null:Number(f.minCapacity),maxCapacity:f.maxCapacity==null?null:Number(f.maxCapacity),available:f.available||'',period:f.period||'',
      eventId:f.eventId==null?null:Number(f.eventId),missionId:f.missionId==null?null:Number(f.missionId),userId:f.userId==null?null:Number(f.userId),sort:f.sort||defaults(this.tab).sort||''},{emitEvent:false});
  }
  emit(){
    const next=cleanFilters({...this.form.getRawValue(),page:0,size:this.filters.size||10} as SearchFilters);
    const signature=(filters:SearchFilters)=>JSON.stringify(Object.entries(cleanFilters(filters))
      .filter(([key])=>key!=='page'&&key!=='size').map(([key,value])=>[key,String(value)]).sort(([a],[b])=>a.localeCompare(b)));
    // A queued debounce must not reset a page after the same filter was applied.
    if(signature(next)!==signature(this.filters))this.changed.emit(next);
  }
  reset(){this.changed.emit({...defaults(this.tab),size:this.filters.size||10});}
  ngOnDestroy(){this.listener.unsubscribe();}
}
