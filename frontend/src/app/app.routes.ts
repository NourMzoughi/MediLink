import { Routes } from '@angular/router';
import { DashboardComponent } from './components/dashboard/dashboard.component';
import { AppointmentsHubComponent } from './components/appointments-hub/appointments-hub.component';
import { DoctorAvailabilityComponent } from './components/doctor-availability/doctor-availability.component';
import { MicroservicePlaceholderComponent } from './components/microservice-placeholder/microservice-placeholder.component';
import { authGuard } from './auth/auth.guard';
import { SessionComponent } from './auth/session.component';
export const routes: Routes = [
  { path: '', redirectTo: 'dashboard', pathMatch: 'full' },
  { path: 'dashboard', component: DashboardComponent, canActivate: [authGuard] },
  { path: 'appointments', canActivate: [authGuard], component: AppointmentsHubComponent , data: { roles: ['ADMIN'] } },
  { path: 'availabilities', canActivate: [authGuard], component: DoctorAvailabilityComponent , data: { roles: ['ADMIN'] } },
  { path: 'users', canActivate: [authGuard], loadComponent: () => import('./components/users/users.component').then(m => m.UsersComponent), data: { roles: ['ADMIN'] } },
  { path: 'blood-donation', canActivate: [authGuard], loadComponent: () => import('./components/blood-donation/blood-donation.component').then(m => m.BloodDonationComponent), data: { roles: ['ADMIN','PATIENT','DOCTOR','VOLUNTEER'] } },
  { path: 'forum', canActivate: [authGuard], loadComponent: () => import('./components/forum.component').then(m => m.ForumComponent) },
  { path: 'billing', canActivate: [authGuard], data: { roles: ['ADMIN','PATIENT'] }, loadComponent: () => import('./components/billing/billing.component').then(m => m.BillingComponent) },
  { path: 'medical-documents', canActivate: [authGuard], data: { roles: ['ADMIN'] },
    loadChildren: () => import('./medical/app.routes').then(m => m.routes) },
  { path: 'notifications', canActivate: [authGuard], component: MicroservicePlaceholderComponent, data: { roles: ['ADMIN'], moduleKey: 'notifications' } },
  { path: 'events/admin', loadComponent: () => import('./components/events/events.component').then(m=>m.EventsComponent), canActivate: [authGuard], data: { roles: ['ADMIN'] } },
  { path: 'events', loadComponent: () => import('./components/events/events.component').then(m=>m.EventsComponent), canActivate: [authGuard] },
  { path: 'forbidden', component: SessionComponent, data: { forbidden: true } },
  { path: 'signed-out', component: SessionComponent },
  { path: '**', redirectTo: 'dashboard' }
];
