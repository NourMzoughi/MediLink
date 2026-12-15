import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { HealthEvent } from '../models/health-event';

@Injectable({ providedIn: 'root' })
export class EventService {
  private readonly apiUrl = 'http://localhost:9000/api/events';

  constructor(private readonly http: HttpClient) {}

  getEvents(): Observable<HealthEvent[]> {
    return this.http.get<HealthEvent[]>(this.apiUrl);
  }
}