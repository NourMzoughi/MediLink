import { Component, OnInit, effect } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterModule } from '@angular/router';
import { AvailabilityService } from '../../services/availability.service';
import { RoleContextService } from '../../services/role-context.service';
import { DoctorAvailability } from '../../models/medical.models';

@Component({
  selector: 'app-doctor-availability',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterModule],
  template: `
    <div class="page-wrapper">
      <div class="page-header">
        <div>
          <h1 class="page-title">Disponibilités des Médecins</h1>
          <p class="page-subtitle">
            {{
              isPatient()
                ? 'Consultez les créneaux horaires disponibles des spécialistes (lecture seule)'
                : 'Configurez les plages horaires hebdomadaires (Entité DoctorAvailability)'
            }}
          </p>
        </div>
        <div class="header-actions">
          <a routerLink="/appointments" class="btn btn-outline">← Retour aux RDV</a>
        </div>
      </div>

      <div *ngIf="successMessage" class="alert alert-success">✅ {{ successMessage }}</div>
      <div *ngIf="errorMessage" class="alert alert-error">⚠️ {{ errorMessage }}</div>

      <div [ngClass]="isPatient() ? '' : 'avail-grid'">
        <!-- Form Card: visible uniquement pour DOCTOR et ADMIN -->
        <div class="card" *ngIf="!isPatient()">
          <h2 style="font-size:1.05rem; font-weight:800; margin-bottom:14px;">Définir un créneau</h2>

          <form (ngSubmit)="saveSlot()">
            <div style="margin-bottom:14px;" *ngIf="isAdmin()">
              <label class="field-label">Médecin</label>
              <select class="input-control" [(ngModel)]="slot.doctorId" name="doctorId" (change)="loadSlots()">
                <option [ngValue]="1">Dr. Specialist #1 (Généraliste)</option>
                <option [ngValue]="2">Dr. Specialist #2 (Dermatologue)</option>
                <option [ngValue]="3">Dr. Specialist #3 (Pédiatre)</option>
                <option [ngValue]="4">Dr. Specialist #4 (Cardiologue)</option>
              </select>
            </div>

            <div *ngIf="isDoctor()" class="doctor-locked-strip">
              🔒 Médecin connecté : <strong>{{ roleCtx.currentUserName() }}</strong>
            </div>

            <div style="margin-bottom:14px;">
              <label class="field-label">Jour de la semaine</label>
              <select class="input-control" [(ngModel)]="slot.dayOfWeek" name="dayOfWeek">
                <option value="MONDAY">Lundi (MONDAY)</option>
                <option value="TUESDAY">Mardi (TUESDAY)</option>
                <option value="WEDNESDAY">Mercredi (WEDNESDAY)</option>
                <option value="THURSDAY">Jeudi (THURSDAY)</option>
                <option value="FRIDAY">Vendredi (FRIDAY)</option>
                <option value="SATURDAY">Samedi (SATURDAY)</option>
                <option value="SUNDAY">Dimanche (SUNDAY)</option>
              </select>
            </div>

            <div style="display:grid; grid-template-columns:1fr 1fr; gap:12px; margin-bottom:14px;">
              <div>
                <label class="field-label">Début</label>
                <input type="time" class="input-control" [(ngModel)]="slot.startTime" name="startTime" required />
              </div>
              <div>
                <label class="field-label">Fin</label>
                <input type="time" class="input-control" [(ngModel)]="slot.endTime" name="endTime" required />
              </div>
            </div>

            <label style="display:flex; align-items:center; gap:8px; font-size:0.88rem; margin-bottom:16px; cursor:pointer;">
              <input type="checkbox" [(ngModel)]="slot.isAvailable" name="isAvailable" />
              Créneau actif et disponible
            </label>

            <button type="submit" class="btn btn-primary" style="width:100%;">
              💾 Enregistrer la disponibilité
            </button>
          </form>
        </div>

        <!-- Slots Table Card -->
        <div class="card">
          <div style="display:flex; justify-content:space-between; align-items:center; gap:12px; flex-wrap:wrap; margin-bottom:14px;">
            <h2 style="font-size:1.05rem; font-weight:800;">
              Créneaux enregistrés (Médecin #{{ slot.doctorId }})
            </h2>

            <!-- Patient : sélecteur pour consulter les créneaux d'un spécialiste -->
            <div *ngIf="isPatient()" style="display:flex; align-items:center; gap:8px;">
              <label class="field-label" style="margin:0;">Spécialiste :</label>
              <select class="input-control" style="width:auto;" [(ngModel)]="slot.doctorId" name="patientDoctorPick" (change)="loadSlots()">
                <option [ngValue]="1">Dr. Specialist #1 (Généraliste)</option>
                <option [ngValue]="2">Dr. Specialist #2 (Dermatologue)</option>
                <option [ngValue]="3">Dr. Specialist #3 (Pédiatre)</option>
                <option [ngValue]="4">Dr. Specialist #4 (Cardiologue)</option>
              </select>
            </div>
          </div>

          <div *ngIf="loading" style="padding:24px; text-align:center; color:#6b7280;">Chargement...</div>

          <div *ngIf="!loading && availabilities.length === 0" style="padding:24px; text-align:center; color:#6b7280;">
            Aucun créneau configuré pour ce médecin.
          </div>

          <div *ngIf="!loading && availabilities.length > 0" class="table-wrap">
            <table class="modern-table">
              <thead>
                <tr>
                  <th>Jour</th>
                  <th>Début</th>
                  <th>Fin</th>
                  <th>Statut</th>
                  <th *ngIf="!isPatient()">Action</th>
                </tr>
              </thead>
              <tbody>
                <tr *ngFor="let a of availabilities">
                  <td><strong>{{ a.dayOfWeek }}</strong></td>
                  <td>{{ a.startTime }}</td>
                  <td>{{ a.endTime }}</td>
                  <td>
                    <span class="badge" [ngClass]="a.isAvailable ? 'badge-completed' : 'badge-cancelled'">
                      {{ a.isAvailable ? 'DISPONIBLE' : 'INDISPONIBLE' }}
                    </span>
                  </td>
                  <td *ngIf="!isPatient()">
                    <button *ngIf="a.id" class="btn btn-soft-rose btn-sm" (click)="deleteSlot(a.id)">
                      🗑 Supprimer
                    </button>
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
        </div>
      </div>
    </div>
  `,
  styles: [`
    .avail-grid {
      display: grid;
      grid-template-columns: 1fr 1.6fr;
      gap: 20px;
    }
    .doctor-locked-strip {
      font-size: 0.8rem;
      color: #1e40af;
      background: #eff6ff;
      border: 1px solid #bfdbfe;
      padding: 8px 12px;
      border-radius: 10px;
      margin-bottom: 14px;
    }
    @media (max-width: 900px) {
      .avail-grid { grid-template-columns: 1fr; }
    }
  `]
})
export class DoctorAvailabilityComponent implements OnInit {
  slot: DoctorAvailability = {
    doctorId: 1,
    dayOfWeek: 'MONDAY',
    startTime: '08:30',
    endTime: '16:30',
    isAvailable: true
  };

  availabilities: DoctorAvailability[] = [];
  loading = false;
  successMessage = '';
  errorMessage = '';

  constructor(
    private availabilityService: AvailabilityService,
    public roleCtx: RoleContextService
  ) {
    effect(() => {
      const role = this.roleCtx.currentRole();
      if (role === 'DOCTOR') {
        this.slot.doctorId = this.roleCtx.currentUserId();
        this.loadSlots();
      }
    });
  }

  ngOnInit(): void {
    if (this.isDoctor()) {
      this.slot.doctorId = this.roleCtx.currentUserId();
    }
    this.loadSlots();
  }

  isPatient(): boolean {
    return this.roleCtx.currentRole() === 'PATIENT';
  }

  isDoctor(): boolean {
    return this.roleCtx.currentRole() === 'DOCTOR';
  }

  isAdmin(): boolean {
    return this.roleCtx.currentRole() === 'ADMIN';
  }

  loadSlots(): void {
    this.loading = true;
    this.availabilityService.getByDoctorId(this.slot.doctorId).subscribe({
      next: (list) => {
        this.availabilities = list;
        this.loading = false;
      },
      error: (err) => {
        this.loading = false;
        this.errorMessage = err.error?.error || 'Erreur de chargement des disponibilités.';
      }
    });
  }

  saveSlot(): void {
    if (this.isPatient()) return;
    const doctorId = this.isDoctor() ? this.roleCtx.currentUserId() : this.slot.doctorId;
    const payload: DoctorAvailability = {
      ...this.slot,
      doctorId,
      startTime: this.slot.startTime.length === 5 ? `${this.slot.startTime}:00` : this.slot.startTime,
      endTime: this.slot.endTime.length === 5 ? `${this.slot.endTime}:00` : this.slot.endTime
    };

    this.availabilityService.setAvailability(payload).subscribe({
      next: () => {
        this.successMessage = 'Disponibilité enregistrée dans MySQL !';
        this.loadSlots();
        setTimeout(() => (this.successMessage = ''), 3500);
      },
      error: (err) => (this.errorMessage = err.error?.error || 'Erreur lors de l’enregistrement.')
    });
  }

  deleteSlot(id: number): void {
    if (this.isPatient()) return;
    this.availabilityService.deleteAvailability(id).subscribe({
      next: () => this.loadSlots(),
      error: (err) => (this.errorMessage = err.error?.error || 'Erreur suppression.')
    });
  }
}
