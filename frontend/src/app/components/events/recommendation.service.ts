import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { environment } from '../../../environments/environment';

export interface VolunteerPreferences {
  skills:string[]; interests:string[]; city:string; cityRequired:boolean; experience:string;
  days:string[]; availableFrom:string|null; availableTo:string|null; preferredTypes:string[];
}
export interface PreferenceState {preferences:VolunteerPreferences; saved:boolean; aiAvailable:boolean;}
export interface RecommendedMission {
  id:number; title:string; description:string; type:string; city:string; location:string;
  startTime:string; endTime:string; availablePlaces:number;
}
export interface Recommendation {mission:RecommendedMission; score:number; reason:string; matchingSkills:string[];}
export interface RecommendationResult {recommendations:Recommendation[]; message?:string;}

@Injectable({providedIn:'root'})
export class RecommendationService {
  private readonly base=environment.gateway+'/api/missions';
  constructor(private http:HttpClient){}
  preferences(){return this.http.get<PreferenceState>(this.base+'/preferences');}
  save(preferences:VolunteerPreferences){return this.http.put<PreferenceState>(this.base+'/preferences',preferences);}
  generate(consent:boolean){return this.http.post<RecommendationResult>(this.base+'/recommendations',{consent});}
  availability(missionIds:number[]){return this.http.post<RecommendedMission[]>(this.base+'/recommendations/availability',{missionIds});}
}
