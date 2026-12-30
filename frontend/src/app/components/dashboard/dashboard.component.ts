import { Component, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule } from '@angular/router';
import { AppointmentService } from '../../services/appointment.service';
import { AvailabilityService } from '../../services/availability.service';
import { AuthService } from '../../auth/auth.service';
import { Appointment } from '../../models/medical.models';

@Component({
  selector: 'app-dashboard',
  standalone: true,
  imports: [CommonModule, RouterModule],
  template: `
    <div class="page-wrapper">
      <div *ngIf="!auth.hasRole('ADMIN')" class="card">
        <h1 class="page-title">Bienvenue {{ auth.name() }}</h1>
        <p class="page-subtitle">Accédez aux événements et à votre espace de participation.</p>
        <a routerLink="/events" class="btn btn-primary" style="margin-top:16px">Voir les événements</a>
      </div>
      <ng-container *ngIf="auth.hasRole('ADMIN')">
      <div class="page-header">
        <div>
          <h1 class="page-title">Administration MediLink</h1>
          <p class="page-subtitle">Gestion globale de la plateforme microservices santé</p>
        </div>
        <div class="header-actions">
          <a routerLink="/appointments" class="btn btn-primary">📅 Ouvrir Gestion RDV</a>
        </div>
      </div>

      <!-- Top KPI Cards (inspired by BioSync Dashboard) -->
      <div class="kpi-grid">
        <div class="kpi-card">
          <div class="kpi-icon icon-blue">📅</div>
          <div>
            <div class="kpi-value">{{ appointments.length }}</div>
            <div class="kpi-label">Rendez-vous enregistrés</div>
          </div>
        </div>

        <div class="kpi-card">
          <div class="kpi-icon icon-amber">⏳</div>
          <div>
            <div class="kpi-value">{{ pendingCount }}</div>
            <div class="kpi-label">Demandes en attente</div>
          </div>
        </div>

        <div class="kpi-card">
          <div class="kpi-icon icon-mint">✔</div>
          <div>
            <div class="kpi-value">{{ completedCount }}</div>
            <div class="kpi-label">Consultations terminées</div>
          </div>
        </div>

        <div class="kpi-card">
          <div class="kpi-icon icon-purple">⏰</div>
          <div>
            <div class="kpi-value">{{ availabilityCount }}</div>
            <div class="kpi-label">Créneaux médecins actifs</div>
          </div>
        </div>
      </div>

      <!-- 3 Action Shortcut Cards (matching screenshot layout) -->
      <div class="action-grid">
        <a routerLink="/appointments" class="action-card border-blue">
          <div class="action-banner icon-blue">📅</div>
          <h3>Rendez-vous & Consultations</h3>
          <p>Réserver un RDV avec questionnaire pré-consultation, confirmer et rédiger le bilan médical.</p>
          <span class="badge badge-completed">Connecté :9000</span>
        </a>

        <a routerLink="/availabilities" class="action-card border-mint">
          <div class="action-banner icon-mint">🩺</div>
          <h3>Disponibilités Médecins</h3>
          <p>Configurer et consulter les créneaux horaires disponibles par spécialiste.</p>
          <span class="badge badge-completed">Connecté :9000</span>
        </a>

        <a routerLink="/notifications" class="action-card border-purple">
          <div class="action-banner icon-purple">🔔</div>
          <h3>Architecture & Bus Asynchrone</h3>
          <p>Architecture distribuée : Eureka (:8761), RabbitMQ (:15672) et appels REST synchrones.</p>
          <span class="badge badge-confirmed">RabbitMQ · Eureka</span>
        </a>
      </div>

      <!-- Microservices Ecosystem Grid -->
      <div class="card">
        <div class="card-top">
          <div>
            <h2 style="font-size:1.1rem; font-weight:700;">Rendez-vous récents (Appointment Service)</h2>
            <p style="font-size:0.82rem; color:#6b7280; margin-top:2px;">
              Données en direct depuis MySQL <code>rdv_consultation_db</code>
            </p>
          </div>
          <a routerLink="/appointments" class="btn btn-outline btn-sm">Voir tout →</a>
        </div>

        <div *ngIf="loading" style="padding:20px; color:#6b7280; text-align:center;">
          Chargement des rendez-vous...
        </div>

        <div *ngIf="!loading && appointments.length === 0" style="padding:24px; color:#6b7280; text-align:center;">
          Aucun rendez-vous trouvé. Cliquez sur « Ouvrir Gestion RDV » pour en créer un.
        </div>

        <div *ngIf="!loading && appointments.length > 0" class="table-wrap">
          <table class="modern-table">
            <thead>
              <tr>
                <th>PATIENT</th>
                <th>MÉDECIN</th>
                <th>DATE & HEURE</th>
                <th>MOTIF</th>
                <th>STATUT</th>
              </tr>
            </thead>
            <tbody>
              <tr *ngFor="let a of appointments.slice(0, 5)" routerLink="/appointments">
                <td><strong>{{ a.patient?.fullName || ('Patient #' + a.patientId) }}</strong></td>
                <td style="color:#3b66f5; font-weight:500;">{{ a.doctor?.fullName || ('Dr. #' + a.doctorId) }}</td>
                <td>{{ a.appointmentDate }} · {{ a.startTime }}</td>
                <td>{{ a.reason }}</td>
                <td>
                  <span class="badge" [ngClass]="'badge-' + a.status.toLowerCase()">
                    {{ a.status }}
                  </span>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>
      </ng-container>
    </div>
  `,
  styles: [`
    .action-grid {
      display: grid;
      grid-template-columns: repeat(auto-fit, minmax(260px, 1fr));
      gap: 18px;
      margin-bottom: 22px;
    }

    .action-card {
      background: #ffffff;
      border-radius: 16px;
      border: 1px solid #e7ecf3;
      padding: 20px;
      text-decoration: none;
      color: inherit;
      box-shadow: 0 4px 18px rgba(15, 23, 42, 0.04);
      display: flex;
      flex-direction: column;
      align-items: center;
      text-align: center;
      transition: transform 0.16s ease, box-shadow 0.16s ease;
    }

    .action-card:hover {
      transform: translateY(-2px);
      box-shadow: 0 10px 24px rgba(15, 23, 42, 0.08);
    }

    .border-mint { border-color: #bbf7d0; }
    .border-blue { border-color: #dbeafe; }
    .border-purple { border-color: #e9d5ff; }

    .action-banner {
      width: 100%;
      height: 64px;
      border-radius: 12px;
      display: flex;
      align-items: center;
      justify-content: center;
      font-size: 1.6rem;
      margin-bottom: 14px;
    }

    .action-card h3 {
      font-size: 1.02rem;
      font-weight: 700;
      margin-bottom: 6px;
      color: #111827;
    }

    .action-card p {
      font-size: 0.82rem;
      color: #6b7280;
      line-height: 1.45;
      margin-bottom: 12px;
    }

    .card-top {
      display: flex;
      justify-content: space-between;
      align-items: center;
      margin-bottom: 16px;
      gap: 12px;
    }
  `]
})
export class DashboardComponent implements OnInit {
  appointments: Appointment[] = [];
  availabilityCount = 0;
  loading = false;

  constructor(
    private appointmentService: AppointmentService,
    private availabilityService: AvailabilityService,
    public auth: AuthService
  ) {}

  ngOnInit(): void {
    if (!this.auth.hasRole('ADMIN')) return;
    this.loading = true;
    this.appointmentService.getAppointments().subscribe({
      next: (list) => {
        this.appointments = list;
        this.loading = false;
      },
      error: () => {
        this.loading = false;
      }
    });

    this.availabilityService.getAll().subscribe({
      next: (slots) => {
        this.availabilityCount = slots.filter((s) => s.isAvailable).length;
      },
      error: () => {}
    });
  }

  get pendingCount(): number {
    return this.appointments.filter((a) => a.status === 'PENDING').length;
  }

  get completedCount(): number {
    return this.appointments.filter((a) => a.status === 'COMPLETED').length;
  }
}
