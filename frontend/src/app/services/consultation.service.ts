import { environment } from '../../environments/environment';
import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { Consultation } from '../models/medical.models';

@Injectable({
  providedIn: 'root'
})
export class ConsultationService {
  private apiUrl = environment.gateway + '/api/consultations';

  constructor(private http: HttpClient) {}

  getAllConsultations(): Observable<Consultation[]> {
    return this.http.get<Consultation[]>(this.apiUrl);
  }

  getByAppointmentId(appointmentId: number): Observable<Consultation> {
    return this.http.get<Consultation>(`${this.apiUrl}/appointment/${appointmentId}`);
  }

  createConsultation(payload: {
    appointmentId: number;
    diagnosis: string;
    notes: string;
    prescription?: string;
  }): Observable<{ message: string; data: Consultation }> {
    return this.http.post<{ message: string; data: Consultation }>(this.apiUrl, payload);
  }

  updateConsultation(
    id: number,
    payload: {
      diagnosis: string;
      notes: string;
      prescription?: string;
    }
  ): Observable<{ message: string; data: Consultation }> {
    return this.http.put<{ message: string; data: Consultation }>(`${this.apiUrl}/${id}`, payload);
  }
}
