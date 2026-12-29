import { CommonModule } from '@angular/common';
import { Component, OnInit } from '@angular/core';
import { HealthEvent } from '../../models/health-event';
import { EventService } from '../../services/event.service';

@Component({
  selector: 'app-events',
  standalone: true,
  imports: [CommonModule],
  template: `
    <div class="page-wrapper">
      <h1 class="page-title">Events</h1>

      <p *ngIf="loading">Loading events…</p>
      <p *ngIf="errorMessage">{{ errorMessage }}</p>
      <p *ngIf="!loading && !errorMessage && events.length === 0">
        No events yet.
      </p>

      <article *ngFor="let event of events" class="card">
        <h2>{{ event.title }}</h2>
        <p>{{ event.description }}</p>
        <p>{{ event.city }} · {{ event.location }}</p>
        <p>{{ event.startDate }} – {{ event.endDate }}</p>
        <p>Status: {{ event.status }}</p>
      </article>
    </div>
  `
})
export class EventsComponent implements OnInit {
  events: HealthEvent[] = [];
  loading = true;
  errorMessage = '';

  constructor(private readonly eventService: EventService) {}

  ngOnInit(): void {
    this.eventService.getEvents().subscribe({
      next: events => {
        this.events = events;
        this.loading = false;
      },
      error: () => {
        this.errorMessage = 'Could not load events. Check that the backend is running.';
        this.loading = false;
      }
    });
  }
}