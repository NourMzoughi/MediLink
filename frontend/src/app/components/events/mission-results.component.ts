import { CommonModule } from '@angular/common';
import { Component, EventEmitter, Input, Output, TemplateRef } from '@angular/core';
import { Mission } from '../../services/event.service';

@Component({
  selector:'app-mission-results',standalone:true,imports:[CommonModule],
  templateUrl:'./mission-results.component.html',styleUrls:['./event-results.css']
})
export class MissionResultsComponent {
  @Input() missions:Mission[]=[];
  @Input() view:'cards'|'table'='cards';
  @Input() loading=false;
  @Input() loadFailed=false;
  @Input({required:true}) actions!:TemplateRef<{ $implicit:Mission }>;
  @Output() sort=new EventEmitter<string>();
  sortBy(field:string){this.sort.emit(field);}
}
