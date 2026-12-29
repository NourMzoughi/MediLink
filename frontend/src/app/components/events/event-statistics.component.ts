import { CommonModule } from '@angular/common';
import { Component, EventEmitter, Input, Output, OnChanges } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { EventAnalytics } from './advanced-search';
import { EventChartComponent } from './event-chart.component';
import { EventKpisComponent } from './event-kpis.component';
import { eventTypes,statusLabels } from './event-labels';

@Component({selector:'app-event-statistics',standalone:true,imports:[CommonModule,FormsModule,EventChartComponent,EventKpisComponent],
template:`<section class="card report-controls"><div><h2>Analyse de l'activité</h2><p class="page-subtitle">Événements par date de début, inscriptions et candidatures par date de dépôt.</p></div>
  <label>Période<select aria-label="Période statistique" [(ngModel)]="period" (ngModelChange)="choose()"><option value="all">Toutes les dates</option><option value="7">7 derniers jours</option><option value="30">30 derniers jours</option><option value="90">90 derniers jours</option><option value="year">Année en cours</option><option value="custom">Personnalisée</option></select></label>
  <ng-container *ngIf="period==='custom'"><label>Du<input type="date" [(ngModel)]="from"></label><label>Au<input type="date" [(ngModel)]="to"></label><button class="btn btn-primary" (click)="choose()">Appliquer</button></ng-container>
  <button class="btn btn-outline" (click)="exported.emit('pdf')">Rapport PDF</button><button class="btn btn-outline" (click)="exported.emit('xlsx')">Rapport Excel</button>
</section><app-event-kpis [data]="data?.kpis"></app-event-kpis>
<div *ngIf="data" class="chart-grid"><app-event-chart *ngFor="let chart of charts" [title]="chart.title" [type]="chart.type" [horizontal]="chart.horizontal" [points]="points(chart.key)"></app-event-chart></div>`,
styles:[`.report-controls{display:flex;align-items:end;gap:12px;flex-wrap:wrap}.report-controls div{flex:1 1 270px}.report-controls label{display:flex;flex-direction:column;font-size:.8rem;gap:5px}select,input{padding:8px;border:1px solid var(--border);border-radius:8px;background:white}.chart-grid{display:grid;grid-template-columns:repeat(auto-fit,minmax(min(100%,340px),1fr));gap:16px;margin-top:16px}`]
})
export class EventStatisticsComponent implements OnChanges {
  @Input() data?:EventAnalytics;
  @Input() filters:{startDate?:string;endDate?:string}={};
  @Output() range=new EventEmitter<{startDate?:string;endDate?:string}>();
  @Output() exported=new EventEmitter<'pdf'|'xlsx'>();
  period='all';from='';to='';
  private chartPoints:Record<string,{label:string;value:number}[]>={};
  private readonly emptyPoints:{label:string;value:number}[]=[];
  ngOnChanges(){
    this.chartPoints=Object.fromEntries(Object.entries(this.data?.charts||{}).map(([key,points])=>
      [key,points.map(p=>({label:eventTypes[p.label]||statusLabels[p.label]||p.label,value:p.value}))]));
    if(this.filters.startDate||this.filters.endDate){this.from=this.filters.startDate||'';this.to=this.filters.endDate||'';if(this.period==='all')this.period='custom';}
  }
  readonly charts:{key:string;title:string;type:'bar'|'doughnut'|'line';horizontal:boolean}[]=[
    {key:'types',title:'Événements par type',type:'doughnut',horizontal:false},
    {key:'statuses',title:'Événements par statut',type:'doughnut',horizontal:false},
    {key:'registrations',title:'Inscriptions par mois',type:'line',horizontal:false},
    {key:'applications',title:'Candidatures par mois',type:'line',horizontal:false},
    {key:'applicationStatuses',title:'Candidatures par statut',type:'doughnut',horizontal:false},
    {key:'topEvents',title:'Top 5 des événements',type:'bar',horizontal:true},
    {key:'occupancy',title:'Remplissage par événement (%)',type:'bar',horizontal:true},
    {key:'cities',title:'Événements par ville',type:'bar',horizontal:true}
  ];
  points(key:string){return this.chartPoints[key]||this.emptyPoints;}
  choose(){
    const date=(d:Date)=>new Date(d.getTime()-d.getTimezoneOffset()*60000).toISOString().slice(0,10);
    const now=new Date();
    if(this.period==='all'){this.range.emit({});return;}
    if(this.period==='custom'){this.range.emit({startDate:this.from||undefined,endDate:this.to||undefined});return;}
    const start=this.period==='year'?new Date(now.getFullYear(),0,1):new Date(now.getFullYear(),now.getMonth(),now.getDate()-Number(this.period)+1);
    this.range.emit({startDate:date(start),endDate:date(now)});
  }
}
