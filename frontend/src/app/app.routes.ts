import { Routes } from '@angular/router';
import { DashboardComponent } from './components/dashboard/dashboard.component';
import { AppointmentsHubComponent } from './components/appointments-hub/appointments-hub.component';
import { DoctorAvailabilityComponent } from './components/doctor-availability/doctor-availability.component';
import { MicroservicePlaceholderComponent } from './components/microservice-placeholder/microservice-placeholder.component';

export const routes: Routes = [
  { path: '', redirectTo: 'dashboard', pathMatch: 'full' },
  { path: 'dashboard', component: DashboardComponent },
  { path: 'appointments', component: AppointmentsHubComponent },
  { path: 'availabilities', component: DoctorAvailabilityComponent },
  { path: 'users', loadComponent: () => import('./components/users/users.component').then(m => m.UsersComponent) },
  { path: 'blood-donation', component: MicroservicePlaceholderComponent, data: { moduleKey: 'blood-donation' } },
  { path: 'events', component: MicroservicePlaceholderComponent, data: { moduleKey: 'events' } },
  { path: 'forum', loadComponent: () => import('./components/forum.component').then(m => m.ForumComponent) },
  { path: 'medical-documents', component: MicroservicePlaceholderComponent, data: { moduleKey: 'medical-documents' } },
  { path: 'notifications', component: MicroservicePlaceholderComponent, data: { moduleKey: 'notifications' } },
  { path: '**', redirectTo: 'dashboard' }
];
