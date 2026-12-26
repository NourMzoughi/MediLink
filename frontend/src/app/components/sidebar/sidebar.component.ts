import { Component } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule } from '@angular/router';
import { FormsModule } from '@angular/forms';
import { RoleContextService } from '../../services/role-context.service';
import { DemoRole } from '../../models/medical.models';

interface SidebarServiceItem {
  route: string;
  title: string;
  subtitle: string;
  icon: string;
  colorClass: string;
  live?: boolean;
}

@Component({
  selector: 'app-sidebar',
  standalone: true,
  imports: [CommonModule, RouterModule, FormsModule],
  template: `
    <aside class="sidebar">
      <!-- Brand Logo -->
      <div class="brand">
        <div class="brand-circle">
          <span>+</span>
        </div>
        <div>
          <div class="brand-name">MediLink</div>
          <div class="brand-tag">Microservices Santé</div>
        </div>
      </div>

      <!-- Main Navigation -->
      <nav class="nav-scroll">
        <a
          routerLink="/dashboard"
          routerLinkActive="active"
          class="nav-item dashboard-item"
        >
          <span class="nav-icon icon-neutral">⊞</span>
          <div class="nav-text">
            <div class="nav-title">Dashboard</div>
          </div>
        </a>

        <div class="section-label">MICROSERVICES</div>

        <a
          *ngFor="let item of microservices"
          [routerLink]="item.route"
          routerLinkActive="active"
          class="nav-item"
        >
          <span class="nav-icon" [ngClass]="item.colorClass">{{ item.icon }}</span>
          <div class="nav-text">
            <div class="nav-title" [ngClass]="item.colorClass + '-text'">
              {{ item.title }}
              <span *ngIf="item.live" class="live-dot" title="Connecté au backend :9000"></span>
            </div>
            <div class="nav-sub">{{ item.subtitle }}</div>
          </div>
        </a>

        <div class="section-label" style="margin-top: 16px;">BUS PARTAGÉ (ASYNC)</div>

        <a
          routerLink="/notifications"
          routerLinkActive="active"
          class="nav-item"
        >
          <span class="nav-icon icon-amber">🔔</span>
          <div class="nav-text">
            <div class="nav-title">Notifications</div>
            <div class="nav-sub">RabbitMQ · Événements</div>
          </div>
        </a>
      </nav>

      <!-- Bottom User Card + Role Switcher (Demo) -->
      <div class="sidebar-footer">
        <div class="role-switcher">
          <label for="roleSelect">Vue rôle (démo) :</label>
          <select
            id="roleSelect"
            [ngModel]="roleCtx.currentRole()"
            (ngModelChange)="onRoleChange($event)"
          >
            <option value="ADMIN">Administrateur</option>
            <option value="PATIENT">Patient (#101)</option>
            <option value="DOCTOR">Médecin (#1)</option>
          </select>
        </div>

        <div class="user-card">
          <div class="avatar">{{ initials }}</div>
          <div class="user-meta">
            <div class="user-name">{{ roleCtx.currentUserName() }}</div>
            <div class="user-role">{{ roleLabel }}</div>
          </div>
        </div>

        <button class="logout-btn" type="button" (click)="onRoleChange('ADMIN')">
          ↪ Réinitialiser session
        </button>
      </div>
    </aside>
  `,
  styles: [`
    .sidebar {
      width: 260px;
      min-width: 260px;
      height: 100vh;
      position: sticky;
      top: 0;
      background: #ffffff;
      border-right: 1px solid #e7ecf3;
      display: flex;
      flex-direction: column;
      padding: 20px 14px 16px;
    }

    .brand {
      display: flex;
      align-items: center;
      gap: 12px;
      padding: 4px 10px 20px;
    }

    .brand-circle {
      width: 38px;
      height: 38px;
      border-radius: 50%;
      background: linear-gradient(135deg, #3b66f5, #2563eb);
      color: #ffffff;
      display: flex;
      align-items: center;
      justify-content: center;
      font-size: 1.4rem;
      font-weight: 800;
      box-shadow: 0 6px 14px rgba(59, 102, 245, 0.3);
    }

    .brand-name {
      font-size: 1.2rem;
      font-weight: 800;
      color: #111827;
      letter-spacing: -0.02em;
    }

    .brand-tag {
      font-size: 0.72rem;
      color: #6b7280;
      font-weight: 500;
    }

    .nav-scroll {
      flex: 1;
      overflow-y: auto;
      display: flex;
      flex-direction: column;
      gap: 4px;
      padding-right: 2px;
    }

    .section-label {
      font-size: 0.68rem;
      font-weight: 700;
      letter-spacing: 0.07em;
      color: #9ca3af;
      padding: 12px 12px 4px;
    }

    .nav-item {
      display: flex;
      align-items: center;
      gap: 12px;
      padding: 10px 12px;
      border-radius: 12px;
      text-decoration: none;
      color: #374151;
      transition: all 0.16s ease;
    }

    .nav-item:hover {
      background: #f4f7fb;
    }

    .nav-item.active {
      background: #f1f5ff;
      box-shadow: inset 3px 0 0 #3b66f5;
    }

    .dashboard-item.active {
      background: #f3f5f9;
      box-shadow: none;
    }

    .nav-icon {
      width: 32px;
      height: 32px;
      border-radius: 9px;
      display: flex;
      align-items: center;
      justify-content: center;
      font-size: 1rem;
      flex-shrink: 0;
    }

    .icon-neutral { background: #f3f4f6; color: #4b5563; }
    .c-blue { background: #e8efff; color: #3b66f5; }
    .c-mint { background: #dcfce7; color: #10b981; }
    .c-rose { background: #fee2e2; color: #ef4444; }
    .c-amber { background: #fef3c7; color: #d97706; }
    .c-purple { background: #ede9fe; color: #7c3aed; }
    .c-teal { background: #ccfbf1; color: #0d9488; }

    .c-blue-text { color: #2563eb; }
    .c-mint-text { color: #059669; }
    .c-rose-text { color: #dc2626; }
    .c-amber-text { color: #d97706; }
    .c-purple-text { color: #7c3aed; }
    .c-teal-text { color: #0f766e; }

    .nav-text {
      min-width: 0;
      flex: 1;
    }

    .nav-title {
      font-size: 0.87rem;
      font-weight: 700;
      display: flex;
      align-items: center;
      gap: 6px;
    }

    .nav-sub {
      font-size: 0.72rem;
      color: #9ca3af;
      white-space: nowrap;
      overflow: hidden;
      text-overflow: ellipsis;
      margin-top: 1px;
    }

    .live-dot {
      width: 7px;
      height: 7px;
      border-radius: 50%;
      background: #10b981;
      display: inline-block;
      box-shadow: 0 0 0 2px #dcfce7;
    }

    .sidebar-footer {
      border-top: 1px solid #eef2f7;
      padding-top: 12px;
      margin-top: 8px;
    }

    .role-switcher {
      margin-bottom: 10px;
      padding: 0 4px;
    }
    .role-switcher label {
      display: block;
      font-size: 0.7rem;
      font-weight: 600;
      color: #6b7280;
      margin-bottom: 4px;
    }
    .role-switcher select {
      width: 100%;
      padding: 6px 10px;
      font-size: 0.8rem;
      border-radius: 8px;
      border: 1px solid #dce3ee;
      background: #f8fafc;
      color: #111827;
      font-weight: 600;
    }

    .user-card {
      display: flex;
      align-items: center;
      gap: 10px;
      padding: 8px 6px;
    }

    .avatar {
      width: 36px;
      height: 36px;
      border-radius: 50%;
      background: #3b66f5;
      color: #ffffff;
      font-size: 0.82rem;
      font-weight: 700;
      display: flex;
      align-items: center;
      justify-content: center;
      flex-shrink: 0;
    }

    .user-name {
      font-size: 0.85rem;
      font-weight: 700;
      color: #111827;
      white-space: nowrap;
      overflow: hidden;
      text-overflow: ellipsis;
      max-width: 170px;
    }

    .user-role {
      font-size: 0.72rem;
      color: #6b7280;
    }

    .logout-btn {
      width: 100%;
      text-align: left;
      background: transparent;
      border: none;
      color: #ef4444;
      font-size: 0.82rem;
      font-weight: 600;
      padding: 7px 10px;
      border-radius: 8px;
      cursor: pointer;
      margin-top: 2px;
    }

    .logout-btn:hover {
      background: #fef2f2;
    }
  `]
})
export class SidebarComponent {
  microservices: SidebarServiceItem[] = [
    {
      route: '/users',
      title: 'Utilisateurs',
      subtitle: 'User Service · Profils',
      icon: '👤',
      colorClass: 'c-blue',
      live: true
    },
    {
      route: '/appointments',
      title: 'Rendez-vous',
      subtitle: 'RDV & Consultations',
      icon: '📅',
      colorClass: 'c-mint',
      live: true
    },
    {
      route: '/blood-donation',
      title: 'Don de Sang',
      subtitle: 'Blood Donation Service',
      icon: '🩸',
      colorClass: 'c-rose'
    },
    {
      route: '/events',
      title: 'Événements',
      subtitle: 'Event & Volunteer',
      icon: '🤝',
      colorClass: 'c-amber'
    },
    {
      route: '/forum',
      title: 'Forum Santé',
      subtitle: 'Forum Service',
      icon: '💬',
      colorClass: 'c-purple'
    },
    {
      route: '/medical-documents',
      title: 'Dossiers Médicaux',
      subtitle: 'Medical Document Service',
      icon: '📄',
      colorClass: 'c-teal'
    }
  ];

  constructor(public roleCtx: RoleContextService) {}

  get initials(): string {
    const role = this.roleCtx.currentRole();
    if (role === 'DOCTOR') return 'DR';
    if (role === 'PATIENT') return 'PT';
    return 'DH';
  }

  get roleLabel(): string {
    const role = this.roleCtx.currentRole();
    if (role === 'DOCTOR') return 'Médecin (Espace Pro)';
    if (role === 'PATIENT') return 'Patient';
    return 'Administrateur';
  }

  onRoleChange(role: DemoRole): void {
    this.roleCtx.setRole(role);
  }
}
