import { CommonModule } from '@angular/common';
import { Component, OnInit, OnDestroy } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { HttpErrorResponse } from '@angular/common/http';
import { Subject, takeUntil } from 'rxjs';
import { AuthService } from '../../auth/auth.service';
import { EventService } from '../../services/event.service';
import { apiError } from '../../auth/api-error';
import { eventTypes } from './event-labels';
import { Recommendation, RecommendationService, VolunteerPreferences, PreferenceState } from './recommendation.service';

@Component({
  selector:'app-mission-recommendations',standalone:true,imports:[CommonModule,FormsModule],
  templateUrl:'./recommendations.component.html',styleUrls:['./recommendations.component.css']
})
export class RecommendationsComponent implements OnInit,OnDestroy {
  readonly skills=['Communication','Accueil','Organisation','Logistique','Premiers secours','Animation','Informatique','Travail en équipe','Langues','Écoute'];
  readonly interests=['Prévention','Solidarité','Don de sang','Éducation','Dépistage','Santé communautaire'];
  readonly cities=['Tunis','Ariana','Ben Arous','La Manouba','Bizerte','Nabeul','Zaghouan','Béja','Jendouba','Le Kef','Siliana','Kairouan',
    'Kasserine','Sidi Bouzid','Sousse','Monastir','Mahdia','Sfax','Gafsa','Tozeur','Kébili','Gabès','Médenine','Tataouine'];
  readonly experience=['Non précisé','Débutant','Intermédiaire','Confirmé'];
  readonly days=[['MONDAY','Lundi'],['TUESDAY','Mardi'],['WEDNESDAY','Mercredi'],['THURSDAY','Jeudi'],['FRIDAY','Vendredi'],['SATURDAY','Samedi'],['SUNDAY','Dimanche']];
  readonly types=Object.entries(eventTypes);
  readonly labels=eventTypes;
  preferences?:VolunteerPreferences;
  saved=false; aiAvailable=false; consent=false;
  loading=true; saving=false; generating=false; applying?:number;
  error=''; message=''; results:Recommendation[]=[]; expanded=new Set<number>();
  private baseline='';
  private readonly destroy$=new Subject<void>();

  constructor(private ai:RecommendationService,private events:EventService,private auth:AuthService){}
  ngOnInit(){
    this.ai.preferences().pipe(takeUntil(this.destroy$)).subscribe({next:state=>{this.setState(state);this.loading=false;},
      error:error=>{this.error=this.errorMessage(error);this.loading=false;}});
  }
  ngOnDestroy(){this.destroy$.next();this.destroy$.complete();}
  get busy(){return this.saving||this.generating||this.applying!==undefined;}
  get dirty(){return JSON.stringify(this.normalized())!==this.baseline;}
  get invalidTimes(){const p=this.normalized();return !!p&&((!!p.availableFrom!==!!p.availableTo)||(!!p.availableFrom&&!!p.availableTo&&p.availableFrom>=p.availableTo));}
  private normalized():VolunteerPreferences|undefined{
    return this.preferences?{...this.preferences,availableFrom:this.preferences.availableFrom||null,
      availableTo:this.preferences.availableTo||null,cityRequired:!!this.preferences.city&&this.preferences.cityRequired}:undefined;
  }
  private setState(state:PreferenceState){
    this.preferences=state.preferences;this.saved=state.saved;this.aiAvailable=state.aiAvailable;
    this.baseline=JSON.stringify(this.normalized());
  }
  toggle(field:'skills'|'interests'|'days'|'preferredTypes',value:string){
    if(!this.preferences)return;
    const current=this.preferences[field];this.preferences={...this.preferences,[field]:current.includes(value)?current.filter(v=>v!==value):[...current,value]};
    this.changed();
  }
  changed(){this.results=[];this.expanded.clear();this.message='';this.consent=false;}
  save(){
    const payload=this.normalized();if(!payload||this.invalidTimes||this.busy)return;
    this.saving=true;this.error=this.message='';
    this.ai.save(payload).pipe(takeUntil(this.destroy$)).subscribe({next:state=>{this.setState(state);this.saving=false;this.message='Préférences enregistrées.';},
      error:error=>{this.error=this.errorMessage(error);this.saving=false;}});
  }
  generate(){
    if(this.busy||!this.saved||this.dirty||!this.consent)return;
    this.generating=true;this.error=this.message='';this.results=[];this.expanded.clear();this.consent=false;
    this.ai.generate(true).pipe(takeUntil(this.destroy$)).subscribe({next:result=>{this.results=result.recommendations;this.message=result.message||'';this.generating=false;},
      error:error=>{this.error=this.errorMessage(error);this.generating=false;}});
  }
  details(id:number){if(this.expanded.has(id))this.expanded.delete(id);else this.expanded.add(id);}
  apply(item:Recommendation){
    const userId=this.auth.profile()?.id;if(!userId||this.busy)return;
    this.applying=item.mission.id;this.error=this.message='';
    this.events.apply(item.mission.id,userId).pipe(takeUntil(this.destroy$)).subscribe({
      next:()=>{
        this.results=this.results.filter(r=>r.mission.id!==item.mission.id);
        const ids=this.results.map(r=>r.mission.id);
        this.ai.availability(ids).pipe(takeUntil(this.destroy$)).subscribe({next:missions=>{
          const available=new Map(missions.map(m=>[m.id,m]));
          this.results=this.results.filter(r=>available.has(r.mission.id)).map(r=>({...r,mission:available.get(r.mission.id)!}));
          this.message='Candidature envoyée. Les missions disponibles ont été actualisées.';this.applying=undefined;
        },error:()=>{this.results=[];this.message='Candidature envoyée. Générez à nouveau pour consulter les missions disponibles.';this.applying=undefined;}});
      },error:error=>{this.error=this.errorMessage(error);this.applying=undefined;}
    });
  }
  private errorMessage(error:unknown){
    if(error instanceof HttpErrorResponse && [400,429,502,503,504].includes(error.status)&&typeof error.error?.message==='string')
      return error.error.message;
    return apiError(error);
  }
}
