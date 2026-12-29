import { environment } from '../../environments/environment';
import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import {
  DoctorProfile,
  DoctorProfileRequest,
  PatientProfile,
  PatientProfileRequest,
  UserProfile,
  UserProfileRequest,
  VolunteerProfile,
  VolunteerProfileRequest
} from '../models/user.models';

@Injectable({
  providedIn: 'root'
})
export class UserService {
  private readonly gatewayBase = environment.gateway + '/api';

  constructor(private http: HttpClient) {}

  // ---- Users (/api/users) ----
  getUsers(): Observable<UserProfile[]> {
    return this.http.get<UserProfile[]>(`${this.gatewayBase}/users`);
  }

  getUserByEmail(email: string): Observable<UserProfile> {
    return this.http.get<UserProfile>(
      `${this.gatewayBase}/users/email/${encodeURIComponent(email)}`
    );
  }

  getCurrentUser(): Observable<UserProfile> {
    return this.http.get<UserProfile>(`${this.gatewayBase}/users/me`);
  }

  createUser(payload: UserProfileRequest): Observable<UserProfile> {
    return this.http.post<UserProfile>(`${this.gatewayBase}/users`, payload);
  }

  updateUser(id: number, payload: UserProfileRequest): Observable<UserProfile> {
    return this.http.put<UserProfile>(`${this.gatewayBase}/users/${id}`, payload);
  }

  deleteUser(id: number): Observable<string> {
    return this.http.delete(`${this.gatewayBase}/users/${id}`, {
      responseType: 'text'
    });
  }

  // ---- Patients (/api/patients) ----
  getPatients(): Observable<PatientProfile[]> {
    return this.http.get<PatientProfile[]>(`${this.gatewayBase}/patients`);
  }

  createPatient(payload: PatientProfileRequest): Observable<PatientProfile> {
    return this.http.post<PatientProfile>(`${this.gatewayBase}/patients`, payload);
  }

  deletePatient(id: number): Observable<string> {
    return this.http.delete(`${this.gatewayBase}/patients/${id}`, {
      responseType: 'text'
    });
  }

  // ---- Doctors (/api/doctors) ----
  getDoctors(): Observable<DoctorProfile[]> {
    return this.http.get<DoctorProfile[]>(`${this.gatewayBase}/doctors`);
  }

  getDoctorsBySpecialty(specialty: string): Observable<DoctorProfile[]> {
    return this.http.get<DoctorProfile[]>(
      `${this.gatewayBase}/doctors/specialty/${encodeURIComponent(specialty)}`
    );
  }

  createDoctor(payload: DoctorProfileRequest): Observable<DoctorProfile> {
    return this.http.post<DoctorProfile>(`${this.gatewayBase}/doctors`, payload);
  }

  deleteDoctor(id: number): Observable<string> {
    return this.http.delete(`${this.gatewayBase}/doctors/${id}`, {
      responseType: 'text'
    });
  }

  // ---- Volunteers (/api/volunteers) ----
  getVolunteers(): Observable<VolunteerProfile[]> {
    return this.http.get<VolunteerProfile[]>(`${this.gatewayBase}/volunteers`);
  }

  createVolunteer(payload: VolunteerProfileRequest): Observable<VolunteerProfile> {
    return this.http.post<VolunteerProfile>(`${this.gatewayBase}/volunteers`, payload);
  }

  deleteVolunteer(id: number): Observable<string> {
    return this.http.delete(`${this.gatewayBase}/volunteers/${id}`, {
      responseType: 'text'
    });
  }
}
