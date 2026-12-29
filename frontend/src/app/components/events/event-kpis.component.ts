import { CommonModule } from '@angular/common';
import { Component, Input } from '@angular/core';
import { Kpis } from './advanced-search';
@Component({selector:'app-event-kpis',standalone:true,imports:[CommonModule],
template:`<div class="kpi-grid" *ngIf="data as k">
  <article *ngFor="let tile of tiles" [style.--accent]="tile.color"><span class="icon" aria-hidden="true">{{tile.icon}}</span><div><p>{{tile.label}}</p><strong>{{tile.key==='occupancy'?(k.occupancy | number:'1.0-1')+' %':k[tile.key]}}</strong></div></article>
</div>`,styles:[`.kpi-grid{display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:12px;margin:18px 0}.kpi-grid article{background:white;border:1px solid var(--border);border-radius:12px;padding:15px;display:flex;align-items:center;gap:12px;box-shadow:0 3px 12px #24466a0a}.icon{display:grid;place-items:center;flex:0 0 37px;height:37px;background:color-mix(in srgb,var(--accent) 12%,white);color:var(--accent);border-radius:10px;font-size:22px}.kpi-grid p{font-size:.78rem;color:#576b82;margin:0 0 5px}.kpi-grid strong{font-size:1.55rem;color:#203b5b}@media(min-width:1600px){.kpi-grid{grid-template-columns:repeat(6,minmax(0,1fr))}}@media(max-width:900px){.kpi-grid{grid-template-columns:repeat(2,minmax(0,1fr))}.kpi-grid article{padding:12px;gap:8px}.icon{flex-basis:30px;height:30px}}@media(max-width:350px){.kpi-grid{grid-template-columns:1fr}}`]
})
export class EventKpisComponent {
  @Input() data?:Kpis;
  readonly tiles:{key:keyof Kpis,label:string,icon:string,color:string}[]=[
    {key:'events',label:'Événements',icon:'▦',color:'#2469ca'},{key:'published',label:'Publiés',icon:'✓',color:'#078579'},
    {key:'registrations',label:'Inscriptions actives',icon:'♙',color:'#7356b5'},{key:'availableMissions',label:'Missions disponibles',icon:'◇',color:'#187b9c'},
    {key:'pendingApplications',label:'Candidatures en attente',icon:'◷',color:'#b97416'},{key:'occupancy',label:'Remplissage global',icon:'◔',color:'#1a936f'}
  ];
}
