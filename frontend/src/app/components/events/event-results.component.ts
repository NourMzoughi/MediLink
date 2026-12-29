import { CommonModule } from '@angular/common';
import { Component, EventEmitter, Input, Output, TemplateRef } from '@angular/core';
import { HealthEvent } from '../../models/health-event';
import { eventTypes, statusLabels } from './event-labels';

@Component({
  selector:'app-event-results',standalone:true,imports:[CommonModule],
  templateUrl:'./event-results.component.html',styleUrls:['./event-results.css']
})
export class EventResultsComponent {
  @Input() events:HealthEvent[]=[];
  @Input() view:'cards'|'table'='cards';
  @Input() loading=false;
  @Input() error='';
  @Input({required:true}) actions!:TemplateRef<{ $implicit:HealthEvent }>;
  @Output() sort=new EventEmitter<string>();
  readonly eventTypes=eventTypes;
  readonly statusLabels=statusLabels;
  sortBy(field:string){this.sort.emit(field);}
}
