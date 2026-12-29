import { Component, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { ActivatedRoute, RouterModule } from '@angular/router';

interface ModuleMeta {
  title: string;
  subtitle: string;
  serviceName: string;
  icon: string;
  colorClass: string;
  communication: string;
  features: string[];
}

const MODULES: Record<string, ModuleMeta> = {
  users: {
    title: 'Gestion des Utilisateurs',
    subtitle: 'Microservice User Service · Patients, Médecins & Authentification',
    serviceName: 'USER-SERVICE',
    icon: '👤',
    colorClass: 'icon-blue',
    communication: 'Synchrone (HTTP REST / API Gateway) + Rôles JWT / Keycloak',
    features: [
      'Gestion des comptes Patients, Médecins et Administrateurs',
      'Fournit les profils (nom, email, spécialité) à appointment-service en synchrone',
      'Validation des rôles et accès lors de l’intégration avec l’équipe'
    ]
  },
  'blood-donation': {
    title: 'Don de Sang',
    subtitle: 'Microservice Blood Donation Service · Campagnes & Donneurs',
    serviceName: 'BLOOD-DONATION-SERVICE',
    icon: '🩸',
    colorClass: 'icon-rose',
    communication: 'Asynchrone (RabbitMQ) + REST via API Gateway',
    features: [
      'Gestion des stocks de poches de sang par groupe sanguin',
      'Publication d’alertes urgentes via RabbitMQ vers le service Notifications',
      'Module prêt à être branché sur le microservice de votre coéquipier'
    ]
  },
  events: {
    title: 'Événements & Bénévolat',
    subtitle: 'Microservice Event & Volunteer Service · Actions solidaires',
    serviceName: 'EVENT-VOLUNTEER-SERVICE',
    icon: '🤝',
    colorClass: 'icon-amber',
    communication: 'Asynchrone (RabbitMQ) + REST via API Gateway',
    features: [
      'Création de campagnes médicales et journées de sensibilisation',
      'Inscription des bénévoles et notifications automatiques',
      'Module prêt à être branché sur le microservice de votre coéquipier'
    ]
  },
  forum: {
    title: 'Forum Médical',
    subtitle: 'Microservice Forum Service · Questions & Conseils santé',
    serviceName: 'FORUM-SERVICE',
    icon: '💬',
    colorClass: 'icon-purple',
    communication: 'REST via API Gateway + Événements RabbitMQ',
    features: [
      'Discussions modérées entre patients et professionnels de santé',
      'Notifications asynchrones lors de nouvelles réponses',
      'Module prêt à être branché sur le microservice de votre coéquipier'
    ]
  },
  'medical-documents': {
    title: 'Dossiers Médicaux',
    subtitle: 'Microservice Medical Document Service · Comptes rendus & Ordonnances',
    serviceName: 'MEDICAL-RECORD-SERVICE',
    icon: '📄',
    colorClass: 'icon-mint',
    communication: 'Asynchrone (consomme consultation.completed depuis RabbitMQ)',
    features: [
      'Stockage des analyses, comptes rendus et ordonnances PDF',
      'Peut écouter l’événement RabbitMQ consultation.completed émis par appointment-service',
      'Module prêt à être branché sur le microservice de votre coéquipier'
    ]
  },
  notifications: {
    title: 'Bus Asynchrone & Notifications',
    subtitle: 'Service partagé entre tous les microservices via RabbitMQ',
    serviceName: 'NOTIFICATION-SERVICE (RabbitMQ)',
    icon: '🔔',
    colorClass: 'icon-amber',
    communication: '100 % Asynchrone — Exchange topic : medical_events_exchange',
    features: [
      'Relie tous les microservices sans couplage direct (RabbitMQ :5672 / Dashboard :15672)',
      'Événements émis par appointment-service : appointment.created, appointment.status_updated, appointment.cancelled, consultation.completed',
      'Files durables déjà configurées : notifications_queue & billing_pharmacy_queue'
    ]
  }
};

@Component({
  selector: 'app-microservice-placeholder',
  standalone: true,
  imports: [CommonModule, RouterModule],
  template: `
    <div class="page-wrapper" *ngIf="meta">
      <div class="page-header">
        <div>
          <h1 class="page-title">{{ meta.title }}</h1>
          <p class="page-subtitle">{{ meta.subtitle }}</p>
        </div>
        <div class="header-actions">
          <a routerLink="/appointments" class="btn btn-primary">📅 Aller vers Rendez-vous (Actif)</a>
          <a routerLink="/dashboard" class="btn btn-outline">← Retour</a>
        </div>
      </div>

      <div class="kpi-grid">
        <div class="kpi-card">
          <div class="kpi-icon" [ngClass]="meta.colorClass">{{ meta.icon }}</div>
          <div>
            <div class="kpi-value" style="font-size:1.15rem;">{{ meta.serviceName }}</div>
            <div class="kpi-label">Identifiant Eureka</div>
          </div>
        </div>

        <div class="kpi-card">
          <div class="kpi-icon icon-purple">🔗</div>
          <div>
            <div class="kpi-value" style="font-size:0.95rem;">{{ meta.communication }}</div>
            <div class="kpi-label">Mode de communication</div>
          </div>
        </div>
      </div>

      <div class="card">
        <div style="display:flex; justify-content:space-between; align-items:center; margin-bottom:14px; flex-wrap:wrap; gap:8px;">
          <h2 style="font-size:1.08rem; font-weight:800;">Intégration Équipe MediLink</h2>
          <span class="badge badge-pending">En attente du backend de l'équipe</span>
        </div>

        <p style="font-size:0.9rem; color:#4b5563; margin-bottom:16px;">
          Cet onglet est prêt dans la sidebar pour naviguer directement vers ce microservice dès que votre coéquipier aura poussé son API dans <code>MediLink</code>.
        </p>

        <ul style="padding-left:20px; display:flex; flex-direction:column; gap:8px; color:#374151; font-size:0.9rem;">
          <li *ngFor="let feat of meta.features">{{ feat }}</li>
        </ul>
      </div>
    </div>
  `
})
export class MicroservicePlaceholderComponent implements OnInit {
  meta: ModuleMeta | null = null;

  constructor(private route: ActivatedRoute) {}

  ngOnInit(): void {
    this.route.data.subscribe((data) => {
      const key = data['moduleKey'] as string;
      this.meta = MODULES[key] || MODULES['users'];
    });
  }
}
