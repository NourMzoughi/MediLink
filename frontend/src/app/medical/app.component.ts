import { Component } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { ChatbotWidgetComponent } from './components/chatbot-widget/chatbot-widget.component';

@Component({
  selector: 'app-medical-shell',
  host: { class: 'ms5' },
  standalone: true,
  imports: [RouterOutlet, RouterLink, RouterLinkActive, ChatbotWidgetComponent],
  template: `
    <div data-bs-theme="light">
    <nav class="navbar navbar-expand navbar-dark bg-primary shadow-sm">
      <div class="container-fluid px-4">
        <a class="navbar-brand fw-semibold" routerLink="/medical-documents/records">
          <i class="bi bi-heart-pulse me-2"></i>MediLink <span class="fw-light">· Medical records</span>
        </a>
        <ul class="navbar-nav">
          <li class="nav-item">
            <a class="nav-link" routerLink="/medical-documents/records" routerLinkActive="active"
               [routerLinkActiveOptions]="{ exact: false }"><i class="bi bi-folder2-open me-1"></i>Records</a>
          </li>
          <li class="nav-item">
            <a class="nav-link" routerLink="/medical-documents/statistics" routerLinkActive="active">
              <i class="bi bi-bar-chart-line me-1"></i>Statistics</a>
          </li>
        </ul>
      </div>
    </nav>
    <main class="container-fluid px-4 py-4">
      <router-outlet />
    </main>
    <app-chatbot-widget />
    </div>
  `
})
export class MedicalShellComponent {}
