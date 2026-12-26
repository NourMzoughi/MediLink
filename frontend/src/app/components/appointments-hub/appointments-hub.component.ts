import { Component, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterModule } from '@angular/router';
import { AppointmentService } from '../../services/appointment.service';
import { ConsultationService } from '../../services/consultation.service';
import { AvailabilityService } from '../../services/availability.service';
import { RoleContextService } from '../../services/role-context.service';
import {
  Appointment,
  AppointmentStatus,
  CreateAppointmentPayload,
  DoctorAvailability
} from '../../models/medical.models';

@Component({
  selector: 'app-appointments-hub',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterModule],
  template: `
    <div class="page-wrapper">
      <!-- Page Header matching BioSync Gestion RDV -->
      <div class="page-header">
        <div>
          <h1 class="page-title">Gestion des Rendez-vous</h1>
          <p class="page-subtitle">
            Gérez les rendez-vous médicaux, questionnaires pré-consultation et bilans médecins
          </p>
        </div>

        <div class="header-actions">
          <button
            *ngIf="roleCtx.currentRole() !== 'DOCTOR'"
            class="btn btn-primary"
            (click)="openNewModal()"
          >
            + Nouveau RDV
          </button>
          <a routerLink="/availabilities" class="btn btn-purple">
            ⏰ Disponibilités
          </a>
          <a routerLink="/dashboard" class="btn btn-outline">
            ← Retour
          </a>
        </div>
      </div>

      <!-- Feedback Banners -->
      <div *ngIf="bannerSuccess" class="alert alert-success">✅ {{ bannerSuccess }}</div>
      <div *ngIf="bannerError" class="alert alert-error">⚠️ {{ bannerError }}</div>

      <!-- 4 KPI Stat Cards -->
      <div class="kpi-grid">
        <div class="kpi-card">
          <div class="kpi-icon icon-blue">📅</div>
          <div>
            <div class="kpi-value">{{ filteredAppointments.length }}</div>
            <div class="kpi-label">Total RDV</div>
          </div>
        </div>
        <div class="kpi-card">
          <div class="kpi-icon icon-amber">⏳</div>
          <div>
            <div class="kpi-value">{{ countByStatus('PENDING') }}</div>
            <div class="kpi-label">En attente</div>
          </div>
        </div>
        <div class="kpi-card">
          <div class="kpi-icon icon-mint">✔</div>
          <div>
            <div class="kpi-value">{{ countByStatus('CONFIRMED') }}</div>
            <div class="kpi-label">Confirmés</div>
          </div>
        </div>
        <div class="kpi-card">
          <div class="kpi-icon icon-purple">🩺</div>
          <div>
            <div class="kpi-value">{{ countByStatus('COMPLETED') }}</div>
            <div class="kpi-label">Consultés</div>
          </div>
        </div>
      </div>

      <!-- Search & Filter Bar -->
      <div class="card filter-card">
        <div class="filter-grid">
          <div class="filter-search">
            <label class="field-label">🔍 RECHERCHER</label>
            <input
              type="text"
              class="input-control"
              [(ngModel)]="searchText"
              placeholder="Rechercher par motif, patient ou médecin..."
            />
          </div>

          <div>
            <label class="field-label">📊 STATUT</label>
            <select class="input-control" [(ngModel)]="statusFilter" (change)="loadAppointments()">
              <option value="">Tous</option>
              <option value="PENDING">PENDING (En attente)</option>
              <option value="CONFIRMED">CONFIRMED (Confirmé)</option>
              <option value="COMPLETED">COMPLETED (Terminé)</option>
              <option value="CANCELLED">CANCELLED (Annulé)</option>
            </select>
          </div>

          <div>
            <label class="field-label">👨‍⚕️ MÉDECIN</label>
            <select class="input-control" [(ngModel)]="doctorFilter" (change)="loadAppointments()">
              <option [ngValue]="null">Tous</option>
              <option [ngValue]="0" disabled>Choisir un médecin</option>
                <option *ngFor="let doctor of roleCtx.doctors()" [ngValue]="doctor.id">{{doctor.firstName}} {{doctor.lastName}}</option>
            </select>
          </div>

          <div class="filter-btns">
            <label class="field-label">⚡ ACTIONS</label>
            <div style="display:flex; gap:8px;">
              <button class="btn btn-mint btn-sm" (click)="loadAppointments()">Rechercher</button>
              <button class="btn btn-outline btn-sm" (click)="resetFilters()">Effacer</button>
            </div>
          </div>
        </div>
      </div>

      <!-- Appointments Table Card -->
      <div class="card">
        <div class="table-head-bar">
          <div class="table-title">
            <span>📋</span> Liste des Rendez-vous
            <span class="role-hint" *ngIf="roleCtx.currentRole() !== 'ADMIN'">
              · Vue {{ roleCtx.currentRole() }}
            </span>
          </div>
          <div class="selected-hint" *ngIf="selectedAppt">
            Sélectionné : <strong>#{{ selectedAppt.id }}</strong> — {{ selectedAppt.reason }} ({{ selectedAppt.appointmentDate }})
          </div>
        </div>

        <!-- Action Toolbar -->
        <div class="action-toolbar">
          <button
            *ngIf="!isPatientOnly()"
            class="btn btn-soft-mint btn-sm"
            [disabled]="!selectedAppt || selectedAppt.status !== 'PENDING'"
            (click)="updateSelectedStatus('CONFIRMED')"
            title="Accepter la demande de rendez-vous (Médecin / Admin)"
          >
            ✔ Confirmer
          </button>

          <button
            *ngIf="!isPatientOnly()"
            class="btn btn-primary btn-sm"
            [disabled]="!selectedAppt || selectedAppt.status === 'CANCELLED'"
            (click)="openConsultationModal(selectedAppt!)"
            title="Consulter, rédiger ou modifier le bilan (Médecin / Admin)"
          >
            🩺 {{ selectedAppt?.consultation ? 'Voir / Modifier Bilan' : 'Consulter / Diagnostic' }}
          </button>

          <button
            *ngIf="roleCtx.currentRole() !== 'DOCTOR'"
            class="btn btn-outline btn-sm"
            [disabled]="!selectedAppt || selectedAppt.status === 'COMPLETED' || selectedAppt.status === 'CANCELLED'"
            (click)="openEditModal(selectedAppt!)"
            title="Modifier le rendez-vous et le questionnaire"
          >
            ✏ Modifier
          </button>

          <button
            *ngIf="isPatientOnly()"
            class="btn btn-primary btn-sm"
            [disabled]="!selectedAppt || !selectedAppt.consultation"
            (click)="openConsultationModal(selectedAppt!)"
            title="Consulter le compte rendu du médecin"
          >
            🩺 Voir Bilan
          </button>

          <button
            class="btn btn-soft-amber btn-sm"
            [disabled]="!selectedAppt || !selectedAppt.form"
            (click)="openFormViewer(selectedAppt!)"
          >
            📝 Voir Questionnaire
          </button>

          <button
            class="btn btn-soft-rose btn-sm"
            [disabled]="!selectedAppt || selectedAppt.status === 'COMPLETED' || selectedAppt.status === 'CANCELLED'"
            (click)="updateSelectedStatus('CANCELLED')"
          >
            ✖ Annuler
          </button>

          <button
            *ngIf="!isPatientOnly()"
            class="btn btn-outline btn-sm"
            style="color:#dc2626;"
            [disabled]="!selectedAppt"
            (click)="deleteSelected()"
          >
            🗑 Supprimer
          </button>

          <button class="btn btn-slate btn-sm" (click)="loadAppointments()">
            ↻ Actualiser
          </button>
        </div>

        <div *ngIf="loading" style="padding:32px; text-align:center; color:#6b7280;">
          Chargement des rendez-vous depuis http://localhost:9000...
        </div>

        <div *ngIf="!loading && filteredAppointments.length === 0" style="padding:36px; text-align:center; color:#6b7280;">
          Aucun rendez-vous trouvé. Cliquez sur <strong>+ Nouveau RDV</strong> pour créer un rendez-vous.
        </div>

        <div *ngIf="!loading && filteredAppointments.length > 0" class="table-wrap">
          <table class="modern-table">
            <thead>
              <tr>
                <th>Date / Heure</th>
                <th>Motif</th>
                <th>Statut</th>
                <th>Patient</th>
                <th>Spécialiste</th>
                <th>Questionnaire</th>
                <th>Consultation</th>
              </tr>
            </thead>
            <tbody>
              <tr
                *ngFor="let appt of filteredAppointments"
                (click)="selectedAppt = appt"
                [class.row-pending]="appt.status === 'PENDING'"
                [class.row-cancelled]="appt.status === 'CANCELLED'"
                [class.row-selected]="selectedAppt?.id === appt.id"
              >
                <td>
                  <div><strong>{{ appt.appointmentDate }}</strong></div>
                  <div style="font-size:0.78rem; color:#6b7280;">{{ appt.startTime }} - {{ appt.endTime }}</div>
                </td>
                <td>{{ appt.reason }}</td>
                <td>
                  <span class="badge" [ngClass]="'badge-' + appt.status.toLowerCase()">
                    {{ appt.status }}
                  </span>
                </td>
                <td>{{ appt.patient?.fullName || ('Patient #' + appt.patientId) }}</td>
                <td>
                  <div>{{ appt.doctor?.fullName || ('Dr. #' + appt.doctorId) }}</div>
                  <div style="font-size:0.75rem; color:#6b7280;">{{ appt.doctor?.speciality }}</div>
                </td>
                <td>
                  <button
                    *ngIf="appt.form"
                    type="button"
                    class="btn btn-outline btn-sm"
                    (click)="$event.stopPropagation(); openFormViewer(appt)"
                  >
                    📝 Fiche
                  </button>
                  <span *ngIf="!appt.form" style="color:#9ca3af;">—</span>
                </td>
                <td>
                  <button
                    *ngIf="appt.consultation"
                    type="button"
                    class="btn btn-soft-mint btn-sm"
                    (click)="$event.stopPropagation(); openConsultationModal(appt)"
                  >
                    🩺 Bilan
                  </button>
                  <span *ngIf="!appt.consultation" style="font-size:0.78rem; color:#9ca3af;">À faire</span>
                </td>
              </tr>
            </tbody>
          </table>
        </div>

        <div class="table-foot">
          <span>Total : {{ filteredAppointments.length }} rendez-vous</span>
          <span>API : localhost:9000 · MySQL rdv_consultation_db</span>
        </div>
      </div>

      <!-- MODAL 1: Nouveau Rendez-vous + Questionnaire Pré-Consultation -->
      <div *ngIf="showNewModal" class="modal-backdrop" (click)="showNewModal = false">
        <div class="modal-box" (click)="$event.stopPropagation()">
          <div class="modal-head">
            <div style="display:flex; align-items:center; gap:12px;">
              <div class="kpi-icon icon-blue" style="width:42px; height:42px; font-size:1.2rem;">📅</div>
              <div>
                <h2 style="font-size:1.15rem; font-weight:800;">
                  {{ editingAppointmentId ? ('Modifier le Rendez-vous #' + editingAppointmentId) : 'Nouveau Rendez-vous' }}
                </h2>
                <p style="font-size:0.8rem; color:#6b7280;">
                  {{ editingAppointmentId ? 'Modifiez la date, le motif ou votre questionnaire médical' : 'Remplissez les informations du rendez-vous et le questionnaire médical' }}
                </p>
              </div>
            </div>
            <button class="btn btn-outline btn-sm" (click)="showNewModal = false">✕</button>
          </div>

          <div *ngIf="modalError" class="alert alert-error">⚠️ {{ modalError }}</div>

          <form (ngSubmit)="submitNewAppointment()">
            <div [ngClass]="roleCtx.currentRole() === 'ADMIN' ? 'form-row-2' : ''">
              <div class="fg">
                <label class="field-label">👨‍⚕️ SPÉCIALISTE (doctorId)</label>
                <select class="input-control" [(ngModel)]="newBooking.doctorId" name="doctorId" (change)="loadDoctorSlots(newBooking.doctorId)">
                  <option [ngValue]="0" disabled>Choisir un médecin</option>
                <option *ngFor="let doctor of roleCtx.doctors()" [ngValue]="doctor.id">{{doctor.firstName}} {{doctor.lastName}}</option>
                </select>
              </div>

              <!-- Admin uniquement (à la création) : peut choisir l'ID du patient -->
              <div class="fg" *ngIf="roleCtx.currentRole() === 'ADMIN' && !editingAppointmentId">
                <label class="field-label">👤 ID PATIENT (patientId)</label>
                <input type="number" class="input-control" [(ngModel)]="newBooking.patientId" name="patientId" min="1" required />
              </div>
            </div>

            <!-- Doctor availability helper pill -->
            <div *ngIf="doctorSlots.length > 0" class="avail-strip">
              <span>⏰ Disponibilités du médecin :</span>
              <span *ngFor="let s of doctorSlots" class="badge badge-confirmed" style="font-size:0.7rem;">
                {{ s.dayOfWeek }} {{ s.startTime.slice(0,5) }}-{{ s.endTime.slice(0,5) }}
              </span>
            </div>

            <div class="form-row-3">
              <div class="fg">
                <label class="field-label">📅 DATE *</label>
                <input type="date" class="input-control" [(ngModel)]="newBooking.appointmentDate" name="appointmentDate" required />
              </div>
              <div class="fg">
                <label class="field-label">🕒 DÉBUT *</label>
                <input type="time" class="input-control" [(ngModel)]="newBooking.startTime" name="startTime" required />
              </div>
              <div class="fg">
                <label class="field-label">🕒 FIN *</label>
                <input type="time" class="input-control" [(ngModel)]="newBooking.endTime" name="endTime" required />
              </div>
            </div>

            <div class="fg">
              <label class="field-label">📝 MOTIF DE CONSULTATION *</label>
              <input
                type="text"
                class="input-control"
                [(ngModel)]="newBooking.reason"
                name="reason"
                placeholder="Ex: Douleurs thoraciques et essoufflement"
                required
              />
            </div>

            <div class="medical-box">
              <div class="medical-box-title">🩺 Questionnaire Médical Pré-Consultation (AppointmentForm)</div>

              <div class="fg">
                <label class="field-label">SYMPTÔMES RESSENTIS *</label>
                <textarea
                  class="input-control"
                  rows="2"
                  [(ngModel)]="newBooking.formData.symptoms"
                  name="symptoms"
                  placeholder="Ex: Palpitations et fatigue depuis 3 jours..."
                  required
                ></textarea>
              </div>

              <div class="fg">
                <label class="field-label">RAISON DÉTAILLÉE DE LA VISITE *</label>
                <textarea
                  class="input-control"
                  rows="2"
                  [(ngModel)]="newBooking.formData.reasonForVisit"
                  name="reasonForVisit"
                  placeholder="Ex: Contrôle cardiologique complet..."
                  required
                ></textarea>
              </div>

              <div class="form-row-2">
                <div class="fg">
                  <label class="field-label">ALLERGIES CONNUES</label>
                  <input
                    type="text"
                    class="input-control"
                    [(ngModel)]="newBooking.formData.allergies"
                    name="allergies"
                    placeholder="Ex: Pénicilline, Aucune..."
                  />
                </div>
                <div class="fg">
                  <label class="field-label">MÉDICAMENTS ACTUELS</label>
                  <input
                    type="text"
                    class="input-control"
                    [(ngModel)]="newBooking.formData.currentMedications"
                    name="currentMedications"
                    placeholder="Ex: Paracétamol 1g..."
                  />
                </div>
              </div>

              <div class="fg" style="margin-bottom:0;">
                <label class="field-label">ANTÉCÉDENTS MÉDICAUX</label>
                <input
                  type="text"
                  class="input-control"
                  [(ngModel)]="newBooking.formData.medicalHistory"
                  name="medicalHistory"
                  placeholder="Ex: Hypertension artérielle, chirurgies passées..."
                />
              </div>
            </div>

            <div class="modal-actions">
              <button type="button" class="btn btn-outline" (click)="showNewModal = false">Annuler</button>
              <button type="submit" class="btn btn-primary" [disabled]="submitting">
                {{ submitting ? 'Enregistrement...' : 'Enregistrer' }}
              </button>
            </div>
          </form>
        </div>
      </div>

      <!-- MODAL 2: Questionnaire Pré-Consultation Viewer -->
      <div *ngIf="viewedFormAppt" class="modal-backdrop" (click)="viewedFormAppt = null">
        <div class="modal-box" (click)="$event.stopPropagation()">
          <div class="modal-head">
            <div>
              <h2 style="font-size:1.15rem; font-weight:800;">📝 Questionnaire Pré-Consultation</h2>
              <p style="font-size:0.8rem; color:#6b7280;">
                RDV #{{ viewedFormAppt.id }} · {{ viewedFormAppt.patient?.fullName }} · {{ viewedFormAppt.appointmentDate }}
              </p>
            </div>
            <button class="btn btn-outline btn-sm" (click)="viewedFormAppt = null">✕</button>
          </div>

          <div *ngIf="viewedFormAppt.form as f" class="info-stack">
            <div class="info-card">
              <div class="field-label">SYMPTÔMES</div>
              <div>{{ f.symptoms }}</div>
            </div>
            <div class="info-card info-danger">
              <div class="field-label" style="color:#b91c1c;">⚠️ ALLERGIES</div>
              <div><strong>{{ f.allergies || 'Aucune allergie signalée' }}</strong></div>
            </div>
            <div class="info-card info-mint">
              <div class="field-label" style="color:#047857;">💊 MÉDICAMENTS ACTUELS</div>
              <div>{{ f.currentMedications || 'Aucun' }}</div>
            </div>
            <div class="info-card">
              <div class="field-label">ANTÉCÉDENTS MÉDICAUX</div>
              <div>{{ f.medicalHistory || 'Aucun' }}</div>
            </div>
            <div class="info-card">
              <div class="field-label">RAISON DÉTAILLÉE DE LA VISITE</div>
              <div>{{ f.reasonForVisit }}</div>
            </div>
          </div>

          <div class="modal-actions">
            <button class="btn btn-primary" (click)="viewedFormAppt = null">Fermer</button>
          </div>
        </div>
      </div>

      <!-- MODAL 3: Consultation Médecin (Diagnostic & Ordonnance) -->
      <div *ngIf="consultAppt" class="modal-backdrop" (click)="consultAppt = null">
        <div class="modal-box" (click)="$event.stopPropagation()">
          <div class="modal-head">
            <div>
              <h2 style="font-size:1.15rem; font-weight:800;">🩺 Consultation Médicale — RDV #{{ consultAppt.id }}</h2>
              <p style="font-size:0.8rem; color:#6b7280;">
                {{ consultAppt.patient?.fullName }} · {{ consultAppt.doctor?.fullName }}
              </p>
            </div>
            <button class="btn btn-outline btn-sm" (click)="consultAppt = null">✕</button>
          </div>

          <div *ngIf="consultAppt.form" class="alert alert-info" style="font-size:0.82rem;">
            <strong>Résumé patient :</strong> Symptômes : {{ consultAppt.form.symptoms }} ·
            Allergies : <strong>{{ consultAppt.form.allergies || 'Aucune' }}</strong>
          </div>

          <div *ngIf="consultError" class="alert alert-error">⚠️ {{ consultError }}</div>

          <form (ngSubmit)="submitConsultation()">
            <div class="fg">
              <label class="field-label">DIAGNOSTIC MÉDICAL *</label>
              <textarea
                class="input-control"
                rows="2"
                [(ngModel)]="consultForm.diagnosis"
                name="diagnosis"
                [disabled]="isPatientOnly()"
                placeholder="Ex: Tachycardie sinusale bénigne"
                required
              ></textarea>
            </div>

            <div class="fg">
              <label class="field-label">OBSERVATIONS CLINIQUES *</label>
              <textarea
                class="input-control"
                rows="3"
                [(ngModel)]="consultForm.notes"
                name="notes"
                [disabled]="isPatientOnly()"
                placeholder="Ex: Tension 120/80, ECG normal, repos conseillé."
                required
              ></textarea>
            </div>

            <div class="fg">
              <label class="field-label">ORDONNANCE / PRESCRIPTION</label>
              <textarea
                class="input-control"
                rows="3"
                [(ngModel)]="consultForm.prescription"
                name="prescription"
                [disabled]="isPatientOnly()"
                placeholder="Ex: Magnésium B6 - 1 comprimé/jour pendant 30 jours"
              ></textarea>
            </div>

            <div class="modal-actions">
              <button type="button" class="btn btn-outline" (click)="consultAppt = null">Fermer</button>
              <button
                *ngIf="!isPatientOnly()"
                type="submit"
                class="btn btn-mint"
                [disabled]="savingConsult"
              >
                {{
                  savingConsult
                    ? 'Enregistrement...'
                    : (consultAppt.consultation?.id ? 'Mettre à jour le Bilan' : 'Valider la Consultation (COMPLETED)')
                }}
              </button>
            </div>
          </form>
        </div>
      </div>
    </div>
  `,
  styles: [`
    .filter-card { padding: 18px 22px; }
    .filter-grid {
      display: grid;
      grid-template-columns: 2fr 1fr 1fr auto;
      gap: 14px;
      align-items: end;
    }
    @media (max-width: 960px) {
      .filter-grid { grid-template-columns: 1fr; }
    }

    .table-head-bar {
      display: flex;
      justify-content: space-between;
      align-items: center;
      margin-bottom: 14px;
      flex-wrap: wrap;
      gap: 8px;
    }
    .table-title {
      font-size: 1.05rem;
      font-weight: 800;
      display: flex;
      align-items: center;
      gap: 8px;
    }
    .role-hint { font-size: 0.78rem; font-weight: 600; color: #3b66f5; }
    .selected-hint { font-size: 0.8rem; color: #6b7280; }

    .action-toolbar {
      display: flex;
      gap: 8px;
      flex-wrap: wrap;
      margin-bottom: 16px;
    }

    .table-foot {
      display: flex;
      justify-content: space-between;
      margin-top: 14px;
      font-size: 0.8rem;
      color: #6b7280;
    }

    .fg { margin-bottom: 14px; }
    .form-row-2 { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; }
    .form-row-3 { display: grid; grid-template-columns: 1fr 1fr 1fr; gap: 12px; }
    @media (max-width: 640px) {
      .form-row-2, .form-row-3 { grid-template-columns: 1fr; }
    }

    .avail-strip {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      gap: 6px;
      font-size: 0.78rem;
      color: #475569;
      background: #f8fafc;
      padding: 8px 12px;
      border-radius: 10px;
      margin-bottom: 14px;
    }

    .medical-box {
      background: #f0fdf4;
      border: 1px solid #bbf7d0;
      border-radius: 12px;
      padding: 14px 16px;
      margin-top: 4px;
    }
    .medical-box-title {
      font-size: 0.86rem;
      font-weight: 800;
      color: #065f46;
      margin-bottom: 12px;
    }

    .modal-actions {
      display: flex;
      justify-content: flex-end;
      gap: 10px;
      margin-top: 18px;
    }

    .info-stack { display: flex; flex-direction: column; gap: 10px; }
    .info-card {
      background: #f8fafc;
      border: 1px solid #e7ecf3;
      border-radius: 10px;
      padding: 10px 14px;
      font-size: 0.9rem;
    }
    .info-danger { background: #fef2f2; border-color: #fecaca; }
    .info-mint { background: #f0fdf4; border-color: #bbf7d0; }
  `]
})
export class AppointmentsHubComponent implements OnInit {
  appointments: Appointment[] = [];
  selectedAppt: Appointment | null = null;
  loading = false;

  searchText = '';
  statusFilter = '';
  doctorFilter: number | null = null;

  bannerSuccess = '';
  bannerError = '';

  // New / Edit Appointment Modal
  showNewModal = false;
  editingAppointmentId: number | null = null;
  submitting = false;
  modalError = '';
  doctorSlots: DoctorAvailability[] = [];
  newBooking: CreateAppointmentPayload = this.emptyBooking();

  // Form Viewer Modal
  viewedFormAppt: Appointment | null = null;

  // Consultation Modal
  consultAppt: Appointment | null = null;
  savingConsult = false;
  consultError = '';
  consultForm = { diagnosis: '', notes: '', prescription: '' };

  constructor(
    private appointmentService: AppointmentService,
    private consultationService: ConsultationService,
    private availabilityService: AvailabilityService,
    public roleCtx: RoleContextService
  ) {}

  ngOnInit(): void {
    this.roleCtx.loadDoctors();
    this.loadAppointments();
  }

  emptyBooking(): CreateAppointmentPayload {
    const autoPatientId =
      this.roleCtx.currentRole() === 'PATIENT' ? this.roleCtx.currentUserId() : 0;
    return {
      patientId: autoPatientId,
      doctorId: 0,
      appointmentDate: new Date().toISOString().slice(0, 10),
      startTime: '09:00',
      endTime: '09:30',
      reason: '',
      formData: {
        symptoms: '',
        allergies: '',
        currentMedications: '',
        medicalHistory: '',
        reasonForVisit: ''
      }
    };
  }

  isPatientOnly(): boolean {
    return this.roleCtx.currentRole() === 'PATIENT';
  }

  loadAppointments(): void {
    this.loading = true;
    this.bannerError = '';
    const filter: any = {};
    if (this.statusFilter) filter.status = this.statusFilter;
    if (this.doctorFilter) filter.doctorId = this.doctorFilter;

    this.appointmentService.getAppointments(filter).subscribe({
      next: (data) => {
        this.appointments = data;
        if (this.selectedAppt) {
          this.selectedAppt = data.find((a) => a.id === this.selectedAppt?.id) || null;
        }
        this.loading = false;
      },
      error: (err) => {
        this.loading = false;
        this.bannerError = err.error?.error || 'Impossible de contacter le microservice sur http://localhost:9000.';
      }
    });
  }

  get filteredAppointments(): Appointment[] {
    let list = this.appointments;
    const role = this.roleCtx.currentRole();
    if (role === 'PATIENT') {
      list = list.filter((a) => a.patientId === this.roleCtx.currentUserId());
    } else if (role === 'DOCTOR') {
      list = list.filter((a) => a.doctorId === this.roleCtx.currentUserId());
    }

    const q = this.searchText.trim().toLowerCase();
    if (!q) return list;

    return list.filter(
      (a) =>
        a.reason.toLowerCase().includes(q) ||
        (a.patient?.fullName || '').toLowerCase().includes(q) ||
        (a.doctor?.fullName || '').toLowerCase().includes(q)
    );
  }

  countByStatus(status: AppointmentStatus): number {
    return this.filteredAppointments.filter((a) => a.status === status).length;
  }

  resetFilters(): void {
    this.searchText = '';
    this.statusFilter = '';
    this.doctorFilter = null;
    this.loadAppointments();
  }

  openNewModal(): void {
    if (this.roleCtx.currentRole() === 'DOCTOR') return;
    this.editingAppointmentId = null;
    this.newBooking = this.emptyBooking();
    this.modalError = '';
    this.showNewModal = true;
    this.loadDoctorSlots(this.newBooking.doctorId);
  }

  openEditModal(appt: Appointment): void {
    if (this.roleCtx.currentRole() === 'DOCTOR') return;
    this.editingAppointmentId = appt.id;
    this.modalError = '';
    this.newBooking = {
      patientId: appt.patientId,
      doctorId: appt.doctorId,
      appointmentDate: appt.appointmentDate,
      startTime: appt.startTime.slice(0, 5),
      endTime: appt.endTime.slice(0, 5),
      reason: appt.reason,
      formData: {
        symptoms: appt.form?.symptoms || '',
        allergies: appt.form?.allergies || '',
        currentMedications: appt.form?.currentMedications || '',
        medicalHistory: appt.form?.medicalHistory || '',
        reasonForVisit: appt.form?.reasonForVisit || ''
      }
    };
    this.showNewModal = true;
    this.loadDoctorSlots(this.newBooking.doctorId);
  }

  loadDoctorSlots(doctorId: number): void {
    if (doctorId <= 0) { this.doctorSlots = []; return; }
    this.availabilityService.getByDoctorId(doctorId).subscribe({
      next: (slots) => (this.doctorSlots = slots.filter((s) => s.isAvailable)),
      error: () => (this.doctorSlots = [])
    });
  }

  submitNewAppointment(): void {
    if (this.newBooking.doctorId <= 0 || (this.roleCtx.currentRole() === 'ADMIN' && this.newBooking.patientId <= 0)) {
      this.modalError = 'Sélectionnez un médecin et un patient valides.';
      return;
    }
    if (!this.newBooking.reason || !this.newBooking.formData.symptoms || !this.newBooking.formData.reasonForVisit) {
      this.modalError = 'Veuillez remplir le motif, les symptômes et la raison de la visite.';
      return;
    }

    this.submitting = true;
    this.modalError = '';
    const enforcedPatientId =
      this.roleCtx.currentRole() === 'PATIENT' ? this.roleCtx.currentUserId() : this.newBooking.patientId;

    const payload: CreateAppointmentPayload = {
      ...this.newBooking,
      patientId: enforcedPatientId,
      startTime: this.newBooking.startTime.length === 5 ? `${this.newBooking.startTime}:00` : this.newBooking.startTime,
      endTime: this.newBooking.endTime.length === 5 ? `${this.newBooking.endTime}:00` : this.newBooking.endTime
    };

    if (this.editingAppointmentId) {
      this.appointmentService.updateAppointment(this.editingAppointmentId, payload).subscribe({
        next: () => {
          this.submitting = false;
          this.showNewModal = false;
          this.editingAppointmentId = null;
          this.flashSuccess('Rendez-vous et questionnaire modifiés avec succès !');
          this.loadAppointments();
        },
        error: (err) => {
          this.submitting = false;
          this.modalError = err.error?.error || 'Erreur lors de la modification du rendez-vous.';
        }
      });
      return;
    }

    this.appointmentService.createAppointment(payload).subscribe({
      next: () => {
        this.submitting = false;
        this.showNewModal = false;
        this.flashSuccess('Votre demande de rendez-vous a été envoyée avec succès !');
        this.loadAppointments();
      },
      error: (err) => {
        this.submitting = false;
        this.modalError = err.error?.error || 'Erreur lors de la création du rendez-vous.';
      }
    });
  }

  updateSelectedStatus(status: AppointmentStatus): void {
    if (!this.selectedAppt) return;
    if (this.isPatientOnly() && status !== 'CANCELLED') {
      this.bannerError = 'Un patient ne peut pas confirmer un rendez-vous.';
      return;
    }
    this.appointmentService.updateStatus(this.selectedAppt.id, status).subscribe({
      next: () => {
        this.flashSuccess(`Rendez-vous #${this.selectedAppt?.id} passé à ${status}.`);
        this.loadAppointments();
      },
      error: (err) => (this.bannerError = err.error?.error || 'Erreur mise à jour statut')
    });
  }

  deleteSelected(): void {
    if (!this.selectedAppt || this.isPatientOnly()) return;
    if (!confirm(`Supprimer le rendez-vous #${this.selectedAppt.id} ?`)) return;

    const id = this.selectedAppt.id;
    this.appointmentService.deleteAppointment(id).subscribe({
      next: () => {
        this.selectedAppt = null;
        this.flashSuccess(`Rendez-vous #${id} supprimé.`);
        this.loadAppointments();
      },
      error: (err) => (this.bannerError = err.error?.error || 'Erreur suppression')
    });
  }

  openFormViewer(appt: Appointment): void {
    this.viewedFormAppt = appt;
  }

  openConsultationModal(appt: Appointment): void {
    this.consultAppt = appt;
    this.consultError = '';
    if (appt.consultation) {
      this.consultForm = {
        diagnosis: appt.consultation.diagnosis,
        notes: appt.consultation.notes,
        prescription: appt.consultation.prescription || ''
      };
    } else {
      this.consultForm = { diagnosis: '', notes: '', prescription: '' };
    }
  }

  submitConsultation(): void {
    if (this.isPatientOnly()) return;
    if (!this.consultAppt || !this.consultForm.diagnosis || !this.consultForm.notes) {
      this.consultError = 'Le diagnostic et les observations cliniques sont obligatoires.';
      return;
    }

    this.savingConsult = true;
    this.consultError = '';

    if (this.consultAppt.consultation?.id) {
      this.consultationService
        .updateConsultation(this.consultAppt.consultation.id, {
          diagnosis: this.consultForm.diagnosis,
          notes: this.consultForm.notes,
          prescription: this.consultForm.prescription
        })
        .subscribe({
          next: () => {
            this.savingConsult = false;
            this.consultAppt = null;
            this.flashSuccess('Bilan médical mis à jour avec succès !');
            this.loadAppointments();
          },
          error: (err) => {
            this.savingConsult = false;
            this.consultError = err.error?.error || 'Erreur lors de la mise à jour du bilan.';
          }
        });
      return;
    }

    this.consultationService
      .createConsultation({
        appointmentId: this.consultAppt.id,
        diagnosis: this.consultForm.diagnosis,
        notes: this.consultForm.notes,
        prescription: this.consultForm.prescription
      })
      .subscribe({
        next: () => {
          this.savingConsult = false;
          this.consultAppt = null;
          this.flashSuccess('Consultation enregistrée et RDV passé automatiquement à COMPLETED !');
          this.loadAppointments();
        },
        error: (err) => {
          this.savingConsult = false;
          this.consultError = err.error?.error || 'Erreur lors de la sauvegarde.';
        }
      });
  }

  private flashSuccess(msg: string): void {
    this.bannerSuccess = msg;
    setTimeout(() => (this.bannerSuccess = ''), 4500);
  }
}
