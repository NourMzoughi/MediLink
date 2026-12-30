import { CommonModule } from '@angular/common';
import { Component, OnInit } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { firstValueFrom, Observable } from 'rxjs';
import { HealthEvent } from '../../models/health-event';
import { Application, EventInput, EventService, Mission, MissionInput, Registration } from '../../services/event.service';
import { AuthService } from '../../auth/auth.service';
import { statusLabels, eventTypes, registrationLabel, applicationLabel } from './event-labels';
import { apiError } from '../../auth/api-error';

@Component({
  selector: 'app-events',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink],
  templateUrl: './events.component.html',
  styleUrls: ['./events.component.css']
})
export class EventsComponent implements OnInit {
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
  readonly registrationLabel = registrationLabel;
  readonly applicationLabel = applicationLabel;
  loadFailed = false;

  registrationStatus(eventId: number): string | undefined {
    return this.registrations.find(reg => reg.eventId === eventId && reg.userId === this.userId)?.status;
  }

  applicationStatus(missionId: number): string | undefined {
    return this.applications.find(app => app.missionId === missionId && app.userId === this.userId)?.status;
  }

  registrationBlocked(eventId: number): boolean {
    const status = this.registrationStatus(eventId);
    return this.loading || this.loadFailed || this.busy || (!!status && status !== 'CANCELLED');
  }

  applicationBlocked(missionId: number): boolean {
    const status = this.applicationStatus(missionId);
    return this.loading || this.loadFailed || this.busy || (!!status && status !== 'CANCELLED');
  }

  constructor(private service: EventService, public auth: AuthService) {}

  get admin() { return this.auth.hasRole('ADMIN'); }
  get canRegister() { return this.auth.hasRole('PATIENT', 'VOLUNTEER'); }
  get canApply() { return this.auth.hasRole('VOLUNTEER'); }
  get userId() { return this.auth.profile()?.id; }
  ngOnInit(): void { void this.load(); }

  async load(): Promise<void> {
    this.loading = true;
    this.loadFailed = false;
    this.error = '';
    try {
      const [events, missions, registrations, applications] = await Promise.all([
        firstValueFrom(this.service.getEvents()),
        this.auth.hasRole('ADMIN', 'VOLUNTEER') ? firstValueFrom(this.service.missions()) : [],
        this.auth.hasRole('ADMIN', 'PATIENT', 'VOLUNTEER') ? firstValueFrom(this.service.registrations()) : [],
        this.auth.hasRole('ADMIN', 'VOLUNTEER') ? firstValueFrom(this.service.applications()) : []
      ]);
      this.events = events;
      this.missions = missions;
      this.registrations = registrations;
      this.applications = applications;
      if (this.details) this.details = this.events.find(event => event.id === this.details?.id);
    } catch (error) { this.loadFailed = true; this.error = apiError(error); }
    finally { this.loading = false; }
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
  saveMission(): void {
    if (this.missionForm && this.admin) void this.action(this.service.saveMission(this.missionForm, this.missionEditId),
      'Mission enregistrée.', () => this.missionForm = undefined);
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
  eventTitle(id: number): string { return this.events.find(event => event.id === id)?.title || 'Événement #' + id; }
  missionTitle(id: number): string { return this.missions.find(mission => mission.id === id)?.title || 'Mission #' + id; }
  eventById(id: number) { return this.events.find(event => event.id === id); }
}
