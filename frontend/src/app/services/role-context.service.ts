import { Injectable, signal } from '@angular/core';
import { DemoRole } from '../models/medical.models';

@Injectable({
  providedIn: 'root'
})
export class RoleContextService {
  readonly currentRole = signal<DemoRole>('ADMIN');
  readonly currentUserId = signal<number>(1);
  readonly currentUserName = signal<string>('Dhia');

  setRole(role: DemoRole): void {
    this.currentRole.set(role);
    if (role === 'PATIENT') {
      this.currentUserId.set(101);
      this.currentUserName.set('Dhia (Patient #101)');
    } else if (role === 'DOCTOR') {
      this.currentUserId.set(1);
      this.currentUserName.set('Dr. Specialist #1');
    } else {
      this.currentUserId.set(1);
      this.currentUserName.set('Dhia');
    }
  }
}
