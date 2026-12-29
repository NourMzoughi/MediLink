import { environment } from '../../environments/environment';
import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { DoctorAvailability } from '../models/medical.models';

@Injectable({
  providedIn: 'root'
})
export class AvailabilityService {
  private apiUrl = environment.gateway + '/api/availabilities';

  constructor(private http: HttpClient) {}

  getAll(): Observable<DoctorAvailability[]> {
    return this.http.get<DoctorAvailability[]>(this.apiUrl);
  }

  getByDoctorId(doctorId: number): Observable<DoctorAvailability[]> {
    return this.http.get<DoctorAvailability[]>(`${this.apiUrl}/doctor/${doctorId}`);
  }

  setAvailability(slot: DoctorAvailability): Observable<{ message: string; data: DoctorAvailability }> {
    return this.http.post<{ message: string; data: DoctorAvailability }>(this.apiUrl, slot);
  }

  deleteAvailability(id: number): Observable<{ message: string }> {
    return this.http.delete<{ message: string }>(`${this.apiUrl}/${id}`);
  }
}
