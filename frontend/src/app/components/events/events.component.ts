import { CommonModule } from '@angular/common';
import { Component, OnInit, OnDestroy } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { catchError, firstValueFrom, Observable, of, Subject, switchMap, takeUntil } from 'rxjs';
import { HealthEvent } from '../../models/health-event';
import { Application, EventInput, EventService, Mission, MissionInput, Registration } from '../../services/event.service';
import { AuthService } from '../../auth/auth.service';
import { statusLabels, eventTypes, registrationLabel, applicationLabel } from './event-labels';
import { apiError } from '../../auth/api-error';
import { cleanFilters, defaults, EventAnalytics, EventTab, SearchFilters, SearchPage, tabLabels } from './advanced-search';
import { SearchToolbarComponent } from './search-toolbar.component';
import { PaginationComponent } from './pagination.component';
import { EventKpisComponent } from './event-kpis.component';
import { EventStatisticsComponent } from './event-statistics.component';
import { EventResultsComponent } from './event-results.component';
import { MissionResultsComponent } from './mission-results.component';
import { ParticipationTableComponent } from './participation-table.component';
import { RecommendationsComponent } from './recommendations.component';

@Component({
  selector: 'app-events',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink, SearchToolbarComponent, PaginationComponent, EventKpisComponent, EventStatisticsComponent, EventResultsComponent, MissionResultsComponent, ParticipationTableComponent, RecommendationsComponent],
  templateUrl: './events.component.html',
  styleUrls: ['./events.component.css']
})
export class EventsComponent implements OnInit, OnDestroy {
  tab: EventTab='events';
  readonly tabLabels=tabLabels;
  filters: SearchFilters=defaults('events');
  page: SearchPage<unknown>={content:[],totalElements:0,totalPages:0,page:0,size:10,first:true,last:true};
  view:'cards'|'table'='cards';
  globalStats?:EventAnalytics;
  report?:EventAnalytics;
  statsFilters:SearchFilters={};
  private readonly refresh$=new Subject<void>();
  private readonly destroy$=new Subject<void>();
  events: HealthEvent[] = [];
  missions: Mission[] = [];
  registrations: Registration[] = [];
  applications: Application[] = [];
  details?: HealthEvent;
  eventForm?: EventInput;
  eventEditId?: number;
  missionForm?: MissionInput;
  missionEditId?: number;
  loading = true;
  busy = false;
  error = '';
  success = '';
  readonly types = Object.keys(eventTypes);
  readonly statusLabels = statusLabels;
  readonly eventTypes = eventTypes;
  loadFailed = false;

  registrationStatus(eventId: number): string | undefined {
    return this.events.find(event => event.id===eventId)?.ownStatus;
  }

  applicationStatus(missionId: number): string | undefined {
    return this.missions.find(mission=>mission.id===missionId)?.ownStatus;
  }

  eventRegistrationLabel(event:HealthEvent):string {
    const status=this.registrationStatus(event.id);
    return (!status||status==='CANCELLED')&&this.started(event.startDate)?'Inscriptions fermées':registrationLabel(status);
  }
  missionApplicationLabel(mission:Mission):string {
    const status=this.applicationStatus(mission.id);
    return (!status||status==='CANCELLED')&&this.started(mission.startTime)?'Candidatures fermées':applicationLabel(status);
  }
  private started(date?:string):boolean {return !!date&&new Date(date).getTime()<=Date.now();}
  registrationBlocked(eventId: number): boolean {
    const status = this.registrationStatus(eventId);
    return this.loading || this.loadFailed || this.busy || this.started(this.events.find(e=>e.id===eventId)?.startDate) || (!!status && status !== 'CANCELLED');
  }

  applicationBlocked(missionId: number): boolean {
    const status = this.applicationStatus(missionId);
    return this.loading || this.loadFailed || this.busy || this.started(this.missions.find(m=>m.id===missionId)?.startTime) || (!!status && status !== 'CANCELLED');
  }

  constructor(private service: EventService, public auth: AuthService,private router:Router,private route:ActivatedRoute) {}

  get admin() { return this.auth.hasRole('ADMIN'); }
  get canRegister() { return this.auth.hasRole('PATIENT', 'VOLUNTEER'); }
  get canApply() { return this.auth.hasRole('VOLUNTEER'); }
  get userId() { return this.auth.profile()?.id; }
  get tabs(): EventTab[] {
    if(this.admin)return ['events','missions','registrations','applications','statistics'];
    if(this.canApply)return ['events','missions','registrations','applications','recommendations'];
    if(this.canRegister)return ['events','registrations'];
    return ['events'];
  }
  get exportAllowed(){return this.admin||this.tab==='registrations'&&this.canRegister||this.tab==='applications'&&this.canApply;}
  ngOnInit(): void {
    this.refresh$.pipe(switchMap(()=>{
      this.loading=true;this.loadFailed=false;this.error='';
      const tab=this.tab;
      if(tab==='recommendations')return of(null);
      const request:Observable<SearchPage<HealthEvent|Mission|Registration|Application>|EventAnalytics>=tab==='statistics'
        ?this.service.statistics(this.statsFilters):this.service.search(tab,this.filters);
      return request.pipe(catchError(error=>{this.error=apiError(error);this.loadFailed=true;return of(null);}));
    }),takeUntil(this.destroy$)).subscribe(result=>{
      this.loading=false;
      if(!result){
        this.events=[];this.missions=[];this.registrations=[];this.applications=[];
        this.page={content:[],totalElements:0,totalPages:0,page:0,size:this.filters.size||10,first:true,last:true};
        if(this.tab==='statistics')this.report=undefined;
        return;
      }
      if('kpis' in result){this.report=result;return;}
      this.page=result;
      this.events=this.tab==='events'?result.content as HealthEvent[]:[];
      this.missions=this.tab==='missions'?result.content as Mission[]:[];
      this.registrations=this.tab==='registrations'?result.content as Registration[]:[];
      this.applications=this.tab==='applications'?result.content as Application[]:[];
      if(this.details){const updated=this.events.find(event=>event.id===this.details?.id);if(updated)this.details=updated;}
      if(result.page>0&&!result.content.length){this.changePage(Math.max(0,result.totalPages-1));}
    });
    this.route.queryParams.pipe(takeUntil(this.destroy$)).subscribe(params=>{
      const requested=params['tab'] as EventTab;
      this.tab=this.tabs.includes(requested)?requested:'events';
      this.view=params['view']==='table'?'table':'cards';
      const f=defaults(this.tab);
      for(const key of ['keyword','status','type','city','startDate','endDate','minCapacity','maxCapacity','available','period','eventId','missionId','sort'] as const)
        if(params[key]!==undefined)(f as Record<string,unknown>)[key]=params[key];
      if(params['size']&&[5,10,20,50].includes(Number(params['size'])))f.size=Number(params['size']);
      if(params['page']&&Number.isInteger(Number(params['page']))&&Number(params['page'])>=0)f.page=Number(params['page']);
      if(this.admin && this.filters.userId && this.tab===requested)f.userId=this.filters.userId;
      this.filters=f;if(this.tab==='statistics')this.statsFilters={startDate:f.startDate,endDate:f.endDate};this.refresh$.next();
    });
    this.refreshKpis();
  }
  ngOnDestroy(){this.destroy$.next();this.destroy$.complete();}
  private navigate(tab:EventTab,filters:SearchFilters,view=this.view){
    const safe={...cleanFilters(filters)};delete safe.userId;
    const params:Record<string,unknown>={...safe,tab:tab==='events'?undefined:tab,view:view==='cards'?undefined:view};
    const base=defaults(tab);
    if(params['page']===0)delete params['page'];
    if(params['size']===base.size)delete params['size'];
    if(params['sort']===base.sort)delete params['sort'];
    void this.router.navigate([], {relativeTo:this.route,queryParams:params,replaceUrl:true});
  }
  selectTab(tab:EventTab){
    if(!this.tabs.includes(tab)||tab===this.tab)return;
    this.details=undefined;this.eventForm=undefined;this.missionForm=undefined;this.tab=tab;this.filters=defaults(tab);this.events=[];this.missions=[];this.registrations=[];this.applications=[];
    this.navigate(tab,this.filters);
  }
  changeFilters(filters:SearchFilters){
    const next=cleanFilters({...filters,page:0});
    const previous=this.filters;
    const old=JSON.stringify(cleanFilters(previous));this.filters=next;
    if(JSON.stringify(next)===old)return;
    this.navigate(this.tab,next);
    // A profile filter is deliberately kept out of the URL.
    if(previous.userId!==next.userId)this.refresh$.next();
  }
  changePage(page:number){this.navigate(this.tab,{...this.filters,page});}
  changeSize(size:number){this.navigate(this.tab,{...this.filters,page:0,size});}
  changeView(view:'cards'|'table'){this.navigate(this.tab,this.filters,view);}
  sortBy(field:string){
    const direction=this.filters.sort===field+',asc'?'desc':'asc';
    this.changeFilters({...this.filters,sort:field+','+direction});
  }
  load(): void {this.refresh$.next();this.refreshKpis();}
  private refreshKpis(){
    if(this.admin)this.service.statistics().pipe(takeUntil(this.destroy$)).subscribe({next:stats=>this.globalStats=stats,error:error=>this.error=apiError(error)});
  }
  setStatsRange(filters:SearchFilters){this.statsFilters=filters;this.navigate('statistics',{...defaults('statistics'),...filters});}
  async download(format:'pdf'|'xlsx',eventId?:number){
    if(!this.exportAllowed)return;
    try{
      const blob=await firstValueFrom(this.service.export(this.tab,this.tab==='statistics'?this.statsFilters:this.filters,format,eventId));
      const url=URL.createObjectURL(blob);const link=document.createElement('a');link.href=url;link.download='medilink-'+this.tab+'.'+format;
      link.click();setTimeout(()=>URL.revokeObjectURL(url),1000);
    }catch(error){
      const response=error as {status?:number;error?:unknown};
      if(response.error instanceof Blob){
        try{this.error=apiError({...response,error:JSON.parse(await response.error.text())});}
        catch{this.error=apiError(error);}
      }else this.error=apiError(error);
    }
  }
  async showDetails(id: number) {
    this.error = '';
    try { this.details = await firstValueFrom(this.service.getEvent(id)); }
    catch (error) { this.error = apiError(error); }
  }

  private future(days: number): string {
    const date = new Date(Date.now() + days * 86400000);
    const local = new Date(date.getTime() - date.getTimezoneOffset() * 60000);
    return local.toISOString().slice(0, 16);
  }

  newEvent(event?: HealthEvent): void {
    if (!this.admin || !this.userId) return;
    this.eventEditId = event?.id;
    this.eventForm = event ? {
      title: event.title, description: event.description, type: event.type, city: event.city, location: event.location,
      startDate: event.startDate.slice(0, 16), endDate: event.endDate.slice(0, 16), capacity: event.capacity, organizerId: event.organizerId
    } : { title: '', description: '', type: 'BLOOD_DONATION', city: '', location: '', startDate: this.future(7),
      endDate: this.future(8), capacity: 20, organizerId: this.userId };
  }

  newMission(event: HealthEvent, mission?: Mission): void {
    if (!this.admin) return;
    this.missionEditId = mission?.id;
    this.missionForm = mission ? { eventId: mission.eventId, title: mission.title, description: mission.description,
      requiredVolunteers: mission.requiredVolunteers, startTime: mission.startTime.slice(0, 16), endTime: mission.endTime.slice(0, 16) }
      : { eventId: event.id, title: '', description: '', requiredVolunteers: 2,
          startTime: event.startDate.slice(0, 16), endTime: event.endDate.slice(0, 16) };
  }

  async action<T>(request: Observable<T>, message: string, done?: () => void): Promise<void> {
    if (this.busy) return;
    this.busy = true;
    this.error = this.success = '';
    try {
      await firstValueFrom(request);
      done?.();
      this.success = message;
      await this.load();
    } catch (error) {
      const message = apiError(error);
      if ((error as { status?: number })?.status === 409) await this.load();
      this.error = message;
    }
    finally { this.busy = false; }
  }

  saveEvent(): void {
    if (this.eventForm && this.admin) void this.action(this.service.saveEvent(this.eventForm, this.eventEditId),
      this.eventEditId ? 'Événement modifié.' : 'Événement créé avec succès.', () => this.eventForm = undefined);
  }
  async editMission(mission: Mission){
    try{this.newMission(await firstValueFrom(this.service.getEvent(mission.eventId)),mission);}catch(error){this.error=apiError(error);}
  }
  saveMission(): void {
    if (this.missionForm && this.admin) void this.action(this.service.saveMission(this.missionForm, this.missionEditId),
      'Mission enregistrée.', () => {this.missionForm = undefined;if(this.tab!=='missions')this.selectTab('missions');});
  }
  publish(event: HealthEvent): void { if (this.admin) void this.action(this.service.status(event.id, 'PUBLISHED'), 'Événement publié avec succès.'); }
  cancelEvent(event: HealthEvent): void { if (this.admin && window.confirm('Annuler cet événement ?')) void this.action(this.service.status(event.id, 'CANCELLED'), 'Événement annulé.'); }
  deleteEvent(event: HealthEvent): void {
    if (this.admin && window.confirm('Supprimer cet événement ?')) void this.action(this.service.deleteEvent(event.id), 'Événement supprimé.');
  }
  deleteMission(mission: Mission): void {
    if (this.admin && window.confirm('Supprimer cette mission ?')) void this.action(this.service.deleteMission(mission.id), 'Mission supprimée.');
  }
  register(event: HealthEvent): void {
    if (this.canRegister && this.userId && !this.registrationBlocked(event.id)) void this.action(this.service.register(event.id, this.userId), 'Inscription enregistrée.');
  }
  apply(mission: Mission): void {
    if (this.canApply && this.userId && !this.applicationBlocked(mission.id)) void this.action(this.service.apply(mission.id, this.userId), 'Candidature envoyée.');
  }
  registrationAction(registration: Registration, action: 'confirm' | 'cancel'): void {
    if ((this.admin || (action === 'cancel' && registration.userId === this.userId)) && (action !== 'cancel' || window.confirm('Annuler cette inscription ?')))
      void this.action(this.service.registrationAction(registration.id, action), action === 'cancel' ? 'Inscription annulée.' : 'Inscription confirmée.');
  }
  applicationAction(application: Application, action: 'accept' | 'reject' | 'cancel'): void {
    if ((this.admin || (action === 'cancel' && application.userId === this.userId)) && (action !== 'cancel' || window.confirm('Annuler cette candidature ?')))
      void this.action(this.service.applicationAction(application.id, action), 'Candidature mise à jour.');
  }
  eventTitle(id: number): string { return this.events.find(event => event.id === id)?.title || this.missions.find(m=>m.eventId===id)?.eventTitle || this.registrations.find(r=>r.eventId===id)?.eventTitle || 'Événement #' + id; }
}
