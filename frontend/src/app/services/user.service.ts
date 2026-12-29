import { Injectable, signal } from '@angular/core';
import { HttpClient, HttpHeaders, HttpParams } from '@angular/common/http';
import { Observable, tap } from 'rxjs';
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
  private readonly gatewayBase = 'http://127.0.0.1:9000/api';
  private readonly keycloakTokenUrl = 'http://127.0.0.1:8180/realms/medilink/protocol/openid-connect/token';

  readonly authToken = signal<string | null>(null);
  readonly authUsername = signal<string | null>(null);

  constructor(private http: HttpClient) {}

  loginWithKeycloak(username: string, password: string): Observable<{ access_token: string }> {
    const body = new HttpParams()
      .set('grant_type', 'password')
      .set('client_id', 'medilink-client')
      .set('username', username)
      .set('password', password);

    return this.http.post<{ access_token: string }>(this.keycloakTokenUrl, body.toString(), {
      headers: new HttpHeaders({ 'Content-Type': 'application/x-www-form-urlencoded' })
    }).pipe(
      tap((res) => {
        this.authToken.set(res.access_token);
        this.authUsername.set(username);
      })
    );
  }

  logoutKeycloak(): void {
    this.authToken.set(null);
    this.authUsername.set(null);
  }

  private authOptions(): { headers?: HttpHeaders } {
    const token = this.authToken();
    return token ? { headers: new HttpHeaders({ Authorization: `Bearer ${token}` }) } : {};
  }

  // ---- Users (/api/users) ----
  getUsers(): Observable<UserProfile[]> {
    return this.http.get<UserProfile[]>(`${this.gatewayBase}/users`, this.authOptions());
  }

  getUserByEmail(email: string): Observable<UserProfile> {
    return this.http.get<UserProfile>(
      `${this.gatewayBase}/users/email/${encodeURIComponent(email)}`,
      this.authOptions()
    );
  }

  getCurrentUser(): Observable<UserProfile> {
    return this.http.get<UserProfile>(`${this.gatewayBase}/users/me`, this.authOptions());
  }

  createUser(payload: UserProfileRequest): Observable<UserProfile> {
    return this.http.post<UserProfile>(`${this.gatewayBase}/users`, payload, this.authOptions());
  }

  updateUser(id: number, payload: UserProfileRequest): Observable<UserProfile> {
    return this.http.put<UserProfile>(`${this.gatewayBase}/users/${id}`, payload, this.authOptions());
  }

  deleteUser(id: number): Observable<string> {
    return this.http.delete(`${this.gatewayBase}/users/${id}`, {
      ...this.authOptions(),
      responseType: 'text'
    });
  }

  // ---- Patients (/api/patients) ----
  getPatients(): Observable<PatientProfile[]> {
    return this.http.get<PatientProfile[]>(`${this.gatewayBase}/patients`, this.authOptions());
  }

  createPatient(payload: PatientProfileRequest): Observable<PatientProfile> {
    return this.http.post<PatientProfile>(`${this.gatewayBase}/patients`, payload, this.authOptions());
  }

  deletePatient(id: number): Observable<string> {
    return this.http.delete(`${this.gatewayBase}/patients/${id}`, {
      ...this.authOptions(),
      responseType: 'text'
    });
  }

  // ---- Doctors (/api/doctors) ----
  getDoctors(): Observable<DoctorProfile[]> {
    return this.http.get<DoctorProfile[]>(`${this.gatewayBase}/doctors`, this.authOptions());
  }

  getDoctorsBySpecialty(specialty: string): Observable<DoctorProfile[]> {
    return this.http.get<DoctorProfile[]>(
      `${this.gatewayBase}/doctors/specialty/${encodeURIComponent(specialty)}`,
      this.authOptions()
    );
  }

  createDoctor(payload: DoctorProfileRequest): Observable<DoctorProfile> {
    return this.http.post<DoctorProfile>(`${this.gatewayBase}/doctors`, payload, this.authOptions());
  }

  deleteDoctor(id: number): Observable<string> {
    return this.http.delete(`${this.gatewayBase}/doctors/${id}`, {
      ...this.authOptions(),
      responseType: 'text'
    });
  }

  // ---- Volunteers (/api/volunteers) ----
  getVolunteers(): Observable<VolunteerProfile[]> {
    return this.http.get<VolunteerProfile[]>(`${this.gatewayBase}/volunteers`, this.authOptions());
  }

  createVolunteer(payload: VolunteerProfileRequest): Observable<VolunteerProfile> {
    return this.http.post<VolunteerProfile>(`${this.gatewayBase}/volunteers`, payload, this.authOptions());
  }

  deleteVolunteer(id: number): Observable<string> {
    return this.http.delete(`${this.gatewayBase}/volunteers/${id}`, {
      ...this.authOptions(),
      responseType: 'text'
    });
  }
}
