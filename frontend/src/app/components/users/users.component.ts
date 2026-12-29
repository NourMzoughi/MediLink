import { Component, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { UserService } from '../../services/user.service';
import {
  DoctorProfile,
  DoctorProfileRequest,
  PatientProfile,
  PatientProfileRequest,
  UserProfile,
  UserProfileRequest,
  UserRole,
  UserStatus,
  VolunteerProfile,
  VolunteerProfileRequest
} from '../../models/user.models';

type ActiveTab = 'users' | 'patients' | 'doctors' | 'volunteers';

@Component({
  selector: 'app-users',
  standalone: true,
  imports: [CommonModule, FormsModule],
  template: `
    <div class="page-wrapper">
      <div class="page-header">
        <div>
          <h1 class="page-title">Utilisateurs & Profils</h1>
          <p class="page-subtitle">
            Connecté à <code>user-service</code> via API Gateway (<code>:9000</code>) · Keycloak optionnel (<code>:8180</code>)
          </p>
        </div>
        <div class="header-actions">
          <button class="btn btn-outline" type="button" (click)="reloadAll()">↻ Actualiser</button>
          <button class="btn btn-primary" type="button" (click)="openNewUserModal()">+ Nouvel utilisateur</button>
        </div>
      </div>

      <!-- Keycloak JWT Bar -->
      <div class="card" style="padding:14px 20px;">
        <div style="display:flex; justify-content:space-between; align-items:center; gap:12px; flex-wrap:wrap;">
          <div>
            <strong>Authentification Keycloak (realm <code>medilink</code>)</strong>
            <div style="font-size:0.8rem; color:#6b7280;" *ngIf="!userService.authToken()">
              Connectez-vous avec un compte Keycloak si la sécurité JWT est activée.
            </div>
            <div style="font-size:0.8rem; color:#059669; font-weight:600;" *ngIf="userService.authToken()">
              Jeton Bearer actif pour : {{ userService.authUsername() }}
            </div>
          </div>

          <div style="display:flex; gap:8px; align-items:center; flex-wrap:wrap;" *ngIf="!userService.authToken()">
            <input class="input-control" style="width:140px;" [(ngModel)]="kcUser" placeholder="Utilisateur" />
            <input class="input-control" style="width:140px;" [(ngModel)]="kcPass" type="password" placeholder="Mot de passe" />
            <button class="btn btn-purple btn-sm" type="button" (click)="loginKeycloak()">🔐 Connexion JWT</button>
          </div>

          <div style="display:flex; gap:8px; align-items:center;" *ngIf="userService.authToken()">
            <button class="btn btn-outline btn-sm" type="button" (click)="loadCurrentUser()">👤 Mon profil (/me)</button>
            <button class="btn btn-soft-rose btn-sm" type="button" (click)="logoutKeycloak()">Déconnexion</button>
          </div>
        </div>
      </div>

      <div *ngIf="feedback" class="alert" [ngClass]="feedbackType === 'error' ? 'alert-error' : 'alert-success'">
        {{ feedback }}
      </div>

      <!-- KPI Cards -->
      <div class="kpi-grid">
        <div class="kpi-card">
          <div class="kpi-icon icon-blue">👥</div>
          <div>
            <div class="kpi-value">{{ users.length }}</div>
            <div class="kpi-label">Utilisateurs</div>
          </div>
        </div>
        <div class="kpi-card">
          <div class="kpi-icon icon-mint">🩺</div>
          <div>
            <div class="kpi-value">{{ patients.length }}</div>
            <div class="kpi-label">Profils Patients</div>
          </div>
        </div>
        <div class="kpi-card">
          <div class="kpi-icon icon-purple">⚕️</div>
          <div>
            <div class="kpi-value">{{ doctors.length }}</div>
            <div class="kpi-label">Profils Médecins</div>
          </div>
        </div>
        <div class="kpi-card">
          <div class="kpi-icon icon-amber">🤝</div>
          <div>
            <div class="kpi-value">{{ volunteers.length }}</div>
            <div class="kpi-label">Profils Bénévoles</div>
          </div>
        </div>
      </div>

      <!-- Tabs -->
      <div style="display:flex; gap:8px; margin-bottom:16px; flex-wrap:wrap;">
        <button class="btn btn-sm" [ngClass]="tab === 'users' ? 'btn-primary' : 'btn-outline'" (click)="tab = 'users'">
          Utilisateurs ({{ users.length }})
        </button>
        <button class="btn btn-sm" [ngClass]="tab === 'patients' ? 'btn-primary' : 'btn-outline'" (click)="tab = 'patients'">
          Patients ({{ patients.length }})
        </button>
        <button class="btn btn-sm" [ngClass]="tab === 'doctors' ? 'btn-primary' : 'btn-outline'" (click)="tab = 'doctors'">
          Médecins ({{ doctors.length }})
        </button>
        <button class="btn btn-sm" [ngClass]="tab === 'volunteers' ? 'btn-primary' : 'btn-outline'" (click)="tab = 'volunteers'">
          Bénévoles ({{ volunteers.length }})
        </button>
      </div>

      <!-- USERS TAB -->
      <div class="card" *ngIf="tab === 'users'">
        <div style="display:flex; justify-content:space-between; align-items:center; gap:10px; margin-bottom:14px; flex-wrap:wrap;">
          <h2 style="font-size:1.05rem; font-weight:800;">Liste des utilisateurs</h2>
          <div style="display:flex; gap:8px; align-items:center;">
            <input class="input-control" style="width:230px;" [(ngModel)]="emailSearch" placeholder="Rechercher par email..." />
            <button class="btn btn-outline btn-sm" type="button" (click)="searchByEmail()">Rechercher</button>
            <button class="btn btn-outline btn-sm" type="button" *ngIf="emailSearch" (click)="clearEmailSearch()">Tout voir</button>
          </div>
        </div>

        <div *ngIf="loading" style="padding:18px; text-align:center; color:#6b7280;">Chargement...</div>

        <div class="table-wrap" *ngIf="!loading">
          <table class="modern-table">
            <thead>
              <tr>
                <th>ID</th>
                <th>NOM COMPLET</th>
                <th>EMAIL</th>
                <th>VILLE / TÉL</th>
                <th>RÔLE</th>
                <th>STATUT</th>
                <th>ACTIONS</th>
              </tr>
            </thead>
            <tbody>
              <tr *ngFor="let u of users">
                <td>#{{ u.id }}</td>
                <td><strong>{{ u.firstName }} {{ u.lastName }}</strong></td>
                <td>{{ u.email }}</td>
                <td>{{ u.city || '—' }} · {{ u.phone || '—' }}</td>
                <td><span class="badge badge-confirmed">{{ u.role }}</span></td>
                <td>
                  <span class="badge"
                    [ngClass]="u.status === 'ACTIVE' ? 'badge-completed' : (u.status === 'INACTIVE' ? 'badge-pending' : 'badge-cancelled')">
                    {{ u.status }}
                  </span>
                </td>
                <td style="display:flex; gap:6px;">
                  <button class="btn btn-outline btn-sm" type="button" (click)="openEditUserModal(u)">Modifier</button>
                  <button class="btn btn-soft-rose btn-sm" type="button" (click)="deleteUser(u)">Supprimer</button>
                </td>
              </tr>
              <tr *ngIf="users.length === 0">
                <td colspan="7" style="text-align:center; color:#6b7280; padding:20px;">Aucun utilisateur trouvé.</td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>

      <!-- PATIENTS TAB -->
      <div class="card" *ngIf="tab === 'patients'">
        <div style="display:flex; justify-content:space-between; align-items:center; margin-bottom:14px;">
          <h2 style="font-size:1.05rem; font-weight:800;">Profils Patients</h2>
          <button class="btn btn-mint btn-sm" type="button" (click)="showPatientForm = !showPatientForm">+ Créer profil patient</button>
        </div>

        <form *ngIf="showPatientForm" (ngSubmit)="createPatient()" style="display:grid; grid-template-columns:repeat(auto-fit,minmax(170px,1fr)); gap:10px; margin-bottom:16px; padding:14px; background:#f8fafc; border-radius:12px;">
          <input class="input-control" type="number" [(ngModel)]="patientForm.userId" name="pUserId" placeholder="User ID" required />
          <input class="input-control" type="date" [(ngModel)]="patientForm.dateOfBirth" name="pDob" required />
          <input class="input-control" [(ngModel)]="patientForm.gender" name="pGender" placeholder="Genre (M / F)" required />
          <input class="input-control" [(ngModel)]="patientForm.emergencyContact" name="pEmergency" placeholder="Contact d'urgence" />
          <button class="btn btn-primary btn-sm" type="submit">Enregistrer</button>
        </form>

        <div class="table-wrap">
          <table class="modern-table">
            <thead>
              <tr><th>ID</th><th>USER ID</th><th>DATE NAISSANCE</th><th>GENRE</th><th>CONTACT URGENCE</th><th>ACTIONS</th></tr>
            </thead>
            <tbody>
              <tr *ngFor="let p of patients">
                <td>#{{ p.id }}</td>
                <td>User #{{ p.userId }}</td>
                <td>{{ p.dateOfBirth }}</td>
                <td>{{ p.gender }}</td>
                <td>{{ p.emergencyContact || '—' }}</td>
                <td><button class="btn btn-soft-rose btn-sm" type="button" (click)="deletePatient(p.id)">Supprimer</button></td>
              </tr>
              <tr *ngIf="patients.length === 0"><td colspan="6" style="text-align:center; color:#6b7280; padding:18px;">Aucun profil patient.</td></tr>
            </tbody>
          </table>
        </div>
      </div>

      <!-- DOCTORS TAB -->
      <div class="card" *ngIf="tab === 'doctors'">
        <div style="display:flex; justify-content:space-between; align-items:center; gap:10px; margin-bottom:14px; flex-wrap:wrap;">
          <h2 style="font-size:1.05rem; font-weight:800;">Profils Médecins</h2>
          <div style="display:flex; gap:8px; align-items:center; flex-wrap:wrap;">
            <input class="input-control" style="width:180px;" [(ngModel)]="specialtyFilter" placeholder="Spécialité..." />
            <button class="btn btn-outline btn-sm" type="button" (click)="filterDoctors()">Filtrer</button>
            <button class="btn btn-mint btn-sm" type="button" (click)="showDoctorForm = !showDoctorForm">+ Créer profil médecin</button>
          </div>
        </div>

        <form *ngIf="showDoctorForm" (ngSubmit)="createDoctor()" style="display:grid; grid-template-columns:repeat(auto-fit,minmax(160px,1fr)); gap:10px; margin-bottom:16px; padding:14px; background:#f8fafc; border-radius:12px;">
          <input class="input-control" type="number" [(ngModel)]="doctorForm.userId" name="dUserId" placeholder="User ID" required />
          <input class="input-control" [(ngModel)]="doctorForm.specialty" name="dSpec" placeholder="Spécialité" required />
          <input class="input-control" [(ngModel)]="doctorForm.licenseNumber" name="dLic" placeholder="N° Licence" required />
          <input class="input-control" [(ngModel)]="doctorForm.workplace" name="dWork" placeholder="Lieu d'exercice" required />
          <input class="input-control" type="number" [(ngModel)]="doctorForm.consultationFee" name="dFee" placeholder="Tarif" required />
          <button class="btn btn-primary btn-sm" type="submit">Enregistrer</button>
        </form>

        <div class="table-wrap">
          <table class="modern-table">
            <thead>
              <tr><th>ID</th><th>USER ID</th><th>SPÉCIALITÉ</th><th>LICENCE</th><th>LIEU</th><th>TARIF</th><th>ACTIONS</th></tr>
            </thead>
            <tbody>
              <tr *ngFor="let d of doctors">
                <td>#{{ d.id }}</td>
                <td>User #{{ d.userId }}</td>
                <td><strong>{{ d.specialty }}</strong></td>
                <td>{{ d.licenseNumber }}</td>
                <td>{{ d.workplace }}</td>
                <td>{{ d.consultationFee }} DT</td>
                <td><button class="btn btn-soft-rose btn-sm" type="button" (click)="deleteDoctor(d.id)">Supprimer</button></td>
              </tr>
              <tr *ngIf="doctors.length === 0"><td colspan="7" style="text-align:center; color:#6b7280; padding:18px;">Aucun profil médecin.</td></tr>
            </tbody>
          </table>
        </div>
      </div>

      <!-- VOLUNTEERS TAB -->
      <div class="card" *ngIf="tab === 'volunteers'">
        <div style="display:flex; justify-content:space-between; align-items:center; margin-bottom:14px;">
          <h2 style="font-size:1.05rem; font-weight:800;">Profils Bénévoles</h2>
          <button class="btn btn-mint btn-sm" type="button" (click)="showVolunteerForm = !showVolunteerForm">+ Créer profil bénévole</button>
        </div>

        <form *ngIf="showVolunteerForm" (ngSubmit)="createVolunteer()" style="display:grid; grid-template-columns:repeat(auto-fit,minmax(170px,1fr)); gap:10px; margin-bottom:16px; padding:14px; background:#f8fafc; border-radius:12px;">
          <input class="input-control" type="number" [(ngModel)]="volunteerForm.userId" name="vUserId" placeholder="User ID" required />
          <input class="input-control" [(ngModel)]="volunteerForm.skills" name="vSkills" placeholder="Compétences" required />
          <input class="input-control" [(ngModel)]="volunteerForm.availability" name="vAvail" placeholder="Disponibilité" required />
          <input class="input-control" [(ngModel)]="volunteerForm.experienceLevel" name="vExp" placeholder="Niveau" required />
          <button class="btn btn-primary btn-sm" type="submit">Enregistrer</button>
        </form>

        <div class="table-wrap">
          <table class="modern-table">
            <thead>
              <tr><th>ID</th><th>USER ID</th><th>COMPÉTENCES</th><th>DISPONIBILITÉ</th><th>EXPÉRIENCE</th><th>ACTIONS</th></tr>
            </thead>
            <tbody>
              <tr *ngFor="let v of volunteers">
                <td>#{{ v.id }}</td>
                <td>User #{{ v.userId }}</td>
                <td>{{ v.skills }}</td>
                <td>{{ v.availability }}</td>
                <td>{{ v.experienceLevel }}</td>
                <td><button class="btn btn-soft-rose btn-sm" type="button" (click)="deleteVolunteer(v.id)">Supprimer</button></td>
              </tr>
              <tr *ngIf="volunteers.length === 0"><td colspan="6" style="text-align:center; color:#6b7280; padding:18px;">Aucun profil bénévole.</td></tr>
            </tbody>
          </table>
        </div>
      </div>

      <!-- MODAL CREATE / EDIT USER -->
      <div class="modal-backdrop" *ngIf="showUserModal">
        <div class="modal-box">
          <div class="modal-head">
            <h2 style="font-size:1.15rem; font-weight:800;">
              {{ editingUserId ? 'Modifier utilisateur #' + editingUserId : 'Créer un utilisateur' }}
            </h2>
            <button class="btn btn-outline btn-sm" type="button" (click)="showUserModal = false">✕</button>
          </div>

          <form (ngSubmit)="saveUser()" style="display:grid; grid-template-columns:1fr 1fr; gap:12px;">
            <div style="grid-column:span 2;">
              <label class="field-label">Keycloak ID</label>
              <input class="input-control" [(ngModel)]="userForm.keycloakId" name="keycloakId" required />
            </div>
            <div>
              <label class="field-label">Prénom</label>
              <input class="input-control" [(ngModel)]="userForm.firstName" name="firstName" required />
            </div>
            <div>
              <label class="field-label">Nom</label>
              <input class="input-control" [(ngModel)]="userForm.lastName" name="lastName" required />
            </div>
            <div>
              <label class="field-label">Email</label>
              <input class="input-control" type="email" [(ngModel)]="userForm.email" name="email" required />
            </div>
            <div>
              <label class="field-label">Téléphone (8 chiffres)</label>
              <input class="input-control" [(ngModel)]="userForm.phone" name="phone" placeholder="12345678" />
            </div>
            <div>
              <label class="field-label">Ville</label>
              <input class="input-control" [(ngModel)]="userForm.city" name="city" />
            </div>
            <div>
              <label class="field-label">Rôle</label>
              <select class="input-control" [(ngModel)]="userForm.role" name="role">
                <option *ngFor="let r of roles" [value]="r">{{ r }}</option>
              </select>
            </div>
            <div>
              <label class="field-label">Statut</label>
              <select class="input-control" [(ngModel)]="userForm.status" name="status">
                <option *ngFor="let s of statuses" [value]="s">{{ s }}</option>
              </select>
            </div>

            <div style="grid-column:span 2; display:flex; justify-content:flex-end; gap:10px; margin-top:8px;">
              <button class="btn btn-outline" type="button" (click)="showUserModal = false">Annuler</button>
              <button class="btn btn-primary" type="submit">Enregistrer</button>
            </div>
          </form>
        </div>
      </div>
    </div>
  `
})
export class UsersComponent implements OnInit {
  tab: ActiveTab = 'users';
  loading = false;
  feedback = '';
  feedbackType: 'success' | 'error' = 'success';

  users: UserProfile[] = [];
  patients: PatientProfile[] = [];
  doctors: DoctorProfile[] = [];
  volunteers: VolunteerProfile[] = [];

  roles: UserRole[] = ['PATIENT', 'DOCTOR', 'VOLUNTEER', 'ADMIN'];
  statuses: UserStatus[] = ['ACTIVE', 'INACTIVE', 'SUSPENDED'];

  emailSearch = '';
  specialtyFilter = '';

  kcUser = 'admin-demo';
  kcPass = 'admin-demo';

  showUserModal = false;
  editingUserId: number | null = null;
  userForm: UserProfileRequest = this.emptyUserForm();

  showPatientForm = false;
  patientForm: PatientProfileRequest = { userId: 1, dateOfBirth: '1998-01-01', gender: 'M', emergencyContact: '' };

  showDoctorForm = false;
  doctorForm: DoctorProfileRequest = { userId: 1, specialty: '', licenseNumber: '', workplace: '', consultationFee: 50 };

  showVolunteerForm = false;
  volunteerForm: VolunteerProfileRequest = { userId: 1, skills: '', availability: '', experienceLevel: '' };

  constructor(public userService: UserService) {}

  ngOnInit(): void {
    this.reloadAll();
  }

  reloadAll(): void {
    this.loading = true;
    this.userService.getUsers().subscribe({
      next: (list) => { this.users = list; this.loading = false; },
      error: (err) => { this.loading = false; this.showError(err); }
    });
    this.userService.getPatients().subscribe({
      next: (list) => { this.patients = list; },
      error: () => {}
    });
    this.userService.getDoctors().subscribe({
      next: (list) => { this.doctors = list; },
      error: () => {}
    });
    this.userService.getVolunteers().subscribe({
      next: (list) => { this.volunteers = list; },
      error: () => {}
    });
  }

  loginKeycloak(): void {
    this.userService.loginWithKeycloak(this.kcUser, this.kcPass).subscribe({
      next: () => {
        this.showSuccess('Connecté à Keycloak (' + this.kcUser + ').');
        this.reloadAll();
      },
      error: (err) => this.showError(err)
    });
  }

  logoutKeycloak(): void {
    this.userService.logoutKeycloak();
    this.showSuccess('Jeton Keycloak effacé.');
  }

  loadCurrentUser(): void {
    this.userService.getCurrentUser().subscribe({
      next: (u) => this.showSuccess(`Profil connecté : ${u.firstName} ${u.lastName} (${u.role}, ${u.status})`),
      error: (err) => this.showError(err)
    });
  }

  searchByEmail(): void {
    if (!this.emailSearch.trim()) {
      this.reloadAll();
      return;
    }
    this.userService.getUserByEmail(this.emailSearch.trim()).subscribe({
      next: (u) => { this.users = [u]; },
      error: (err) => { this.users = []; this.showError(err); }
    });
  }

  clearEmailSearch(): void {
    this.emailSearch = '';
    this.reloadAll();
  }

  openNewUserModal(): void {
    this.editingUserId = null;
    this.userForm = this.emptyUserForm();
    this.showUserModal = true;
  }

  openEditUserModal(u: UserProfile): void {
    this.editingUserId = u.id;
    this.userForm = {
      keycloakId: u.keycloakId,
      firstName: u.firstName,
      lastName: u.lastName,
      email: u.email,
      phone: u.phone || '',
      city: u.city || '',
      role: u.role,
      status: u.status
    };
    this.showUserModal = true;
  }

  saveUser(): void {
    const payload: UserProfileRequest = {
      ...this.userForm,
      phone: this.userForm.phone?.trim() || undefined,
      city: this.userForm.city?.trim() || undefined
    };
    const req$ = this.editingUserId
      ? this.userService.updateUser(this.editingUserId, payload)
      : this.userService.createUser(payload);

    req$.subscribe({
      next: () => {
        this.showUserModal = false;
        this.showSuccess(this.editingUserId ? 'Utilisateur mis à jour.' : 'Utilisateur créé.');
        this.reloadAll();
      },
      error: (err) => this.showError(err)
    });
  }

  deleteUser(u: UserProfile): void {
    this.userService.deleteUser(u.id).subscribe({
      next: () => {
        this.showSuccess(`Utilisateur #${u.id} supprimé.`);
        this.reloadAll();
      },
      error: (err) => this.showError(err)
    });
  }

  createPatient(): void {
    this.userService.createPatient(this.patientForm).subscribe({
      next: () => {
        this.showPatientForm = false;
        this.showSuccess('Profil patient créé.');
        this.reloadAll();
      },
      error: (err) => this.showError(err)
    });
  }

  deletePatient(id: number): void {
    this.userService.deletePatient(id).subscribe({
      next: () => { this.showSuccess(`Profil patient #${id} supprimé.`); this.reloadAll(); },
      error: (err) => this.showError(err)
    });
  }

  filterDoctors(): void {
    const spec = this.specialtyFilter.trim();
    if (!spec) {
      this.reloadAll();
      return;
    }
    this.userService.getDoctorsBySpecialty(spec).subscribe({
      next: (list) => { this.doctors = list; },
      error: (err) => this.showError(err)
    });
  }

  createDoctor(): void {
    this.userService.createDoctor(this.doctorForm).subscribe({
      next: () => {
        this.showDoctorForm = false;
        this.showSuccess('Profil médecin créé.');
        this.reloadAll();
      },
      error: (err) => this.showError(err)
    });
  }

  deleteDoctor(id: number): void {
    this.userService.deleteDoctor(id).subscribe({
      next: () => { this.showSuccess(`Profil médecin #${id} supprimé.`); this.reloadAll(); },
      error: (err) => this.showError(err)
    });
  }

  createVolunteer(): void {
    this.userService.createVolunteer(this.volunteerForm).subscribe({
      next: () => {
        this.showVolunteerForm = false;
        this.showSuccess('Profil bénévole créé.');
        this.reloadAll();
      },
      error: (err) => this.showError(err)
    });
  }

  deleteVolunteer(id: number): void {
    this.userService.deleteVolunteer(id).subscribe({
      next: () => { this.showSuccess(`Profil bénévole #${id} supprimé.`); this.reloadAll(); },
      error: (err) => this.showError(err)
    });
  }

  private emptyUserForm(): UserProfileRequest {
    return {
      keycloakId: 'kc-' + Math.random().toString(36).slice(2, 10),
      firstName: '',
      lastName: '',
      email: '',
      phone: '',
      city: '',
      role: 'PATIENT',
      status: 'ACTIVE'
    };
  }

  private showSuccess(msg: string): void {
    this.feedbackType = 'success';
    this.feedback = msg;
  }

  private showError(err: any): void {
    this.feedbackType = 'error';
    const body = err?.error;
    if (body?.message) {
      this.feedback = `Erreur (${err.status}) : ${body.message}`;
    } else if (body?.messages) {
      this.feedback = `Validation (${err.status}) : ` + JSON.stringify(body.messages);
    } else if (err?.status === 0) {
      this.feedback = 'Service inaccessible (port 9000 / 8081) : vérifiez que Config Server, User Service et API Gateway sont démarrés.';
    } else {
      this.feedback = `Erreur HTTP ${err?.status || 'réseau'} lors de l'appel à user-service.`;
    }
  }
}
