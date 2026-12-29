import { CommonModule } from '@angular/common';
import { Component, EventEmitter, Input, Output, TemplateRef } from '@angular/core';
import { Application, Registration } from '../../services/event.service';
import { statusLabels } from './event-labels';
type Participation=Registration|Application;

@Component({
  selector:'app-participation-table',standalone:true,imports:[CommonModule],styleUrls:['./event-results.css'],
  template:`<section class="card">
    <h2>{{heading}}</h2>
    <p class="empty-state" *ngIf="!entries.length && !loading && !loadFailed">{{emptyMessage}}</p>
    <div class="table-scroll" *ngIf="entries.length">
      <table><thead><tr>
        <th><button (click)="sort.emit(kind==='registrations'?'eventId':'missionId')">{{kind==='registrations'?'Événement':'Mission'}} ↕</button></th>
        <th><button (click)="sort.emit(kind==='registrations'?'registeredAt':'appliedAt')">Date ↕</button></th>
        <th><button (click)="sort.emit('status')">Statut ↕</button></th><th>Actions</th>
      </tr></thead><tbody>
        <tr class="event-row" *ngFor="let entry of entries"><td><strong>{{title(entry)}}</strong><p *ngIf="admin">Profil #{{entry.userId}}</p></td>
          <td>{{date(entry)|date:'dd/MM/yyyy HH:mm'}}</td><td><span class="status-badge" [attr.data-status]="entry.status">{{statusLabels[entry.status]}}</span></td>
          <td><ng-container *ngTemplateOutlet="actions;context:{$implicit:entry}"></ng-container></td>
        </tr>
      </tbody></table>
    </div>
  </section>`
})
export class ParticipationTableComponent {
  @Input() kind:'registrations'|'applications'='registrations';
  @Input() entries:Participation[]=[];
  @Input() admin=false;
  @Input() loading=false;
  @Input() loadFailed=false;
  @Input({required:true}) actions!:TemplateRef<{$implicit:Participation}>;
  @Output() sort=new EventEmitter<string>();
  readonly statusLabels=statusLabels;
  get heading(){return this.kind==='registrations'?(this.admin?'Toutes les inscriptions':'Mes inscriptions'):(this.admin?'Toutes les candidatures':'Mes candidatures');}
  get emptyMessage(){return this.kind==='registrations'?'Aucune inscription correspondante.':'Aucune candidature correspondante.';}
  title(entry:Participation){return 'eventId' in entry?entry.eventTitle||'Événement #'+entry.eventId:entry.missionTitle||'Mission #'+entry.missionId;}
  date(entry:Participation){return 'eventId' in entry?entry.registeredAt:entry.appliedAt;}
}
