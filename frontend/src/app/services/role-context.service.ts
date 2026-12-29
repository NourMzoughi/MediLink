import { Injectable, computed, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { environment } from '../../environments/environment';
import { AuthService } from '../auth/auth.service';

@Injectable({ providedIn: 'root' })
export class RoleContextService {
  constructor(public readonly auth: AuthService, private http: HttpClient) {}
  readonly currentRole = this.auth.role;
  readonly currentUserId = computed(() => this.auth.profile()?.id ?? 0);
  readonly currentUserName = this.auth.name;
  readonly doctors = signal<{id: number; firstName: string; lastName: string}[]>([]);
  loadDoctors(): void {
    if (!this.auth.hasRole('ADMIN')) return;
    this.http.get<{id: number; firstName: string; lastName: string; role: string; status: string}[]>(environment.gateway + '/api/users').subscribe({
      next: users => this.doctors.set(users.filter(user => user.role === 'DOCTOR' && user.status === 'ACTIVE')),
      error: () => this.doctors.set([])
    });
  }
}
