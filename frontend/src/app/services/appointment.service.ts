import { environment } from '../../environments/environment';
import { Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { Appointment, CreateAppointmentPayload, AppointmentStatus } from '../models/medical.models';

@Injectable({
  providedIn: 'root'
})
export class AppointmentService {
  private apiUrl = environment.gateway + '/api/appointments';

  constructor(private http: HttpClient) {}

  getAppointments(filter?: {
    doctorId?: number;
    patientId?: number;
    status?: string;
  }): Observable<Appointment[]> {
    let params = new HttpParams();
    if (filter?.doctorId) params = params.set('doctorId', filter.doctorId.toString());
    if (filter?.patientId) params = params.set('patientId', filter.patientId.toString());
    if (filter?.status) params = params.set('status', filter.status);

    return this.http.get<Appointment[]>(this.apiUrl, { params });
  }

  getAppointmentById(id: number): Observable<Appointment> {
    return this.http.get<Appointment>(`${this.apiUrl}/${id}`);
  }

  createAppointment(payload: CreateAppointmentPayload): Observable<{ message: string; data: Appointment }> {
    return this.http.post<{ message: string; data: Appointment }>(this.apiUrl, payload);
  }

  updateAppointment(
    id: number,
    payload: Partial<CreateAppointmentPayload>
  ): Observable<{ message: string; data: Appointment }> {
    return this.http.put<{ message: string; data: Appointment }>(`${this.apiUrl}/${id}`, payload);
  }

  updateStatus(id: number, status: AppointmentStatus): Observable<{ message: string; data: Appointment }> {
    return this.http.patch<{ message: string; data: Appointment }>(`${this.apiUrl}/${id}/status`, { status });
  }

  deleteAppointment(id: number): Observable<{ message: string }> {
    return this.http.delete<{ message: string }>(`${this.apiUrl}/${id}`);
  }
}
