import { MedicalShellComponent } from './app.component';
import { provideCharts, withDefaultRegisterables } from 'ng2-charts';
import { Routes } from '@angular/router';

export const routes: Routes = [{ path: '', component: MedicalShellComponent, providers: [provideCharts(withDefaultRegisterables())], children: [
  { path: '', redirectTo: 'records', pathMatch: 'full' },
  {
    path: 'records',
    loadComponent: () => import('./pages/records-list/records-list.component').then(m => m.RecordsListComponent),
    title: 'Medical records'
  },
  {
    path: 'records/new',
    loadComponent: () => import('./pages/record-form/record-form.component').then(m => m.RecordFormComponent),
    title: 'New record'
  },
  {
    path: 'records/:id/edit',
    loadComponent: () => import('./pages/record-form/record-form.component').then(m => m.RecordFormComponent),
    title: 'Edit record'
  },
  {
    path: 'records/:id',
    loadComponent: () => import('./pages/record-details/record-details.component').then(m => m.RecordDetailsComponent),
    title: 'Record details'
  },
  {
    path: 'statistics',
    loadComponent: () => import('./pages/statistics/statistics.component').then(m => m.StatisticsComponent),
    title: 'Statistics'
  },
  { path: '**', redirectTo: 'records' }
]}];
