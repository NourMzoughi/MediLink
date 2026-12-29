import { Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { environment } from '../../environments/environment';
import { HealthEvent } from '../models/health-event';
import { cleanFilters, EventAnalytics, EventTab, SearchFilters, SearchPage } from '../components/events/advanced-search';

export type EventInput = Omit<HealthEvent, 'id' | 'status'>;
export interface MissionInput { eventId: number; title: string; description: string; requiredVolunteers: number; startTime: string; endTime: string; }
export interface Mission extends MissionInput { id: number; eventTitle?: string; eventStatus?: string; occupied?: number; availablePlaces?: number; ownStatus?: string; }
export interface Registration { id: number; eventId: number; userId: number; status: string; eventTitle?: string; registeredAt?: string; }
export interface Application { id: number; missionId: number; userId: number; status: string; missionTitle?: string; appliedAt?: string; hoursCompleted?: number; }

@Injectable({ providedIn: 'root' })
export class EventService {
  private readonly api = environment.gateway + '/api';
  constructor(private http: HttpClient) {}
  private params(filters: SearchFilters): HttpParams {
    let params=new HttpParams();
    for(const [key,value] of Object.entries(cleanFilters(filters))) params=params.set(key,String(value));
    return params;
  }
  search(tab: Exclude<EventTab,'statistics'|'recommendations'>, filters: SearchFilters) {
    return this.http.get<SearchPage<HealthEvent | Mission | Registration | Application>>(this.api+'/'+tab+'/search',{params:this.params(filters)});
  }
  statistics(filters: SearchFilters={}) {
    return this.http.get<EventAnalytics>(this.api+'/events/statistics',{params:this.params(filters)});
  }
  export(tab: EventTab, filters: SearchFilters, format: 'pdf'|'xlsx', eventId?:number) {
    const path=eventId?'/events/'+eventId+'/export':tab==='statistics'?'/events/statistics/export':'/'+tab+'/export';
    return this.http.get(this.api+path,{params:this.params(filters).set('format',format),responseType:'blob'});
  }
  getEvents() { return this.http.get<HealthEvent[]>(this.api + '/events'); }
  getEvent(id: number) { return this.http.get<HealthEvent>(this.api + '/events/' + id); }
  saveEvent(body: EventInput, id?: number) {
    return id ? this.http.put<HealthEvent>(this.api + '/events/' + id, body) : this.http.post<HealthEvent>(this.api + '/events', body);
  }
  status(id: number, status: string) { return this.http.patch<HealthEvent>(this.api + '/events/' + id + '/status', null, { params: { status } }); }
  deleteEvent(id: number) { return this.http.delete(this.api + '/events/' + id); }
  missions() { return this.http.get<Mission[]>(this.api + '/missions'); }
  saveMission(body: MissionInput, id?: number) {
    return id ? this.http.put<Mission>(this.api + '/missions/' + id, body) : this.http.post<Mission>(this.api + '/missions', body);
  }
  deleteMission(id: number) { return this.http.delete(this.api + '/missions/' + id); }
  registrations() { return this.http.get<Registration[]>(this.api + '/registrations'); }
  register(eventId: number, userId: number) { return this.http.post<Registration>(this.api + '/registrations', { eventId, userId }); }
  registrationAction(id: number, action: 'confirm' | 'cancel') { return this.http.patch<Registration>(this.api + '/registrations/' + id + '/' + action, null); }
  applications() { return this.http.get<Application[]>(this.api + '/applications'); }
  apply(missionId: number, userId: number) { return this.http.post<Application>(this.api + '/applications', { missionId, userId }); }
  applicationAction(id: number, action: 'accept' | 'reject' | 'cancel') { return this.http.patch<Application>(this.api + '/applications/' + id + '/' + action, null); }
}
