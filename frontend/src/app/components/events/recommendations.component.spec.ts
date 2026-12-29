import { HttpErrorResponse } from '@angular/common/http';
import { of, throwError } from 'rxjs';
import { AuthService } from '../../auth/auth.service';
import { EventService } from '../../services/event.service';
import { RecommendationsComponent } from './recommendations.component';
import { Recommendation, RecommendationService, VolunteerPreferences } from './recommendation.service';

describe('Volunteer mission recommendations',()=>{
  const preferences:VolunteerPreferences={skills:['Accueil'],interests:[],city:'Tunis',cityRequired:false,experience:'Débutant',
    days:[],availableFrom:null,availableTo:null,preferredTypes:[]};
  const item:Recommendation={mission:{id:5,title:'Accueil fictif',description:'Fictif',city:'Tunis',location:'Centre',
    type:'AWARENESS',startTime:'2030-01-01T10:00:00',endTime:'2030-01-01T12:00:00',availablePlaces:2},
    score:90,reason:'Compétence d’accueil pertinente.',matchingSkills:['Accueil']};
  let ai:jasmine.SpyObj<RecommendationService>, events:jasmine.SpyObj<EventService>, component:RecommendationsComponent;
  beforeEach(()=>{
    ai=jasmine.createSpyObj('RecommendationService',['preferences','save','generate','availability']);
    events=jasmine.createSpyObj('EventService',['apply']);
    ai.preferences.and.returnValue(of({preferences,saved:true,aiAvailable:true}));
    ai.save.and.callFake(input=>of({preferences:input,saved:true,aiAvailable:true}));
    ai.generate.and.returnValue(of({recommendations:[item]}));
    ai.availability.and.returnValue(of([]));
    events.apply.and.returnValue(of({id:1,missionId:5,userId:4,status:'PENDING'}));
    component=new RecommendationsComponent(ai,events,{profile:()=>({id:4})} as unknown as AuthService);
    component.ngOnInit();
  });
  afterEach(()=>component.ngOnDestroy());
  it('loads preferences without a provider call and requires consent',()=>{
    expect(ai.preferences).toHaveBeenCalledTimes(1);
    component.generate();expect(ai.generate).not.toHaveBeenCalled();
    component.consent=true;component.generate();
    expect(ai.generate).toHaveBeenCalledOnceWith(true);
    expect(component.results).toEqual([item]);
    expect(component.consent).toBeFalse();
  });
  it('requires saving changed preferences and resets former results',()=>{
    component.toggle('skills','Communication');
    expect(component.dirty).toBeTrue();
    component.consent=true;component.generate();
    expect(ai.generate).not.toHaveBeenCalled();
    component.save();
    expect(ai.save).toHaveBeenCalled();
    expect(component.dirty).toBeFalse();
  });
  it('applies via the existing workflow and refreshes eligible results without a provider call',()=>{
    component.results=[item];
    component.apply(item);
    expect(events.apply).toHaveBeenCalledOnceWith(5,4);
    expect(ai.availability).toHaveBeenCalledOnceWith([]);
    expect(component.results).toEqual([]);
    expect(ai.generate).not.toHaveBeenCalled();
  });
  it('shows an explicit provider error and never presents invented results',()=>{
    ai.generate.and.returnValue(throwError(()=>new HttpErrorResponse({status:503,error:{message:'Clé Groq Event manquante.'}})));
    component.consent=true;component.generate();
    expect(component.error).toBe('Clé Groq Event manquante.');
    expect(component.results).toEqual([]);
  });
});
