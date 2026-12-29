import { Injectable, computed, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { firstValueFrom } from 'rxjs';
import Keycloak from 'keycloak-js';
import { environment } from '../../environments/environment';

export type BusinessRole = 'ADMIN' | 'PATIENT' | 'DOCTOR' | 'VOLUNTEER';
export const BUSINESS_ROLES: readonly BusinessRole[] = ['ADMIN', 'PATIENT', 'DOCTOR', 'VOLUNTEER'];
export interface BusinessProfile {
  id: number;
  keycloakId: string;
  role: BusinessRole;
  status: string;
}

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly keycloak = new Keycloak(environment.keycloak);
  readonly forumModerator = signal(false);
  readonly authenticated = signal(false);
  readonly profile = signal<BusinessProfile | null>(null);
  readonly claims = signal<{ username: string; firstName: string; lastName: string; email: string; sub: string; roles: BusinessRole[] } | null>(null);
  readonly issue = signal('');
  readonly initialized = signal(false);
  private refreshPromise?: Promise<string>;
  private profilePromise?: Promise<boolean>;
  readonly role = computed(() => {
    const profile = this.profile();
    return profile?.status === 'ACTIVE' && this.claims()?.roles.length === 1
      && this.claims()?.roles[0] === profile.role ? profile.role : null;
  });
  readonly name = computed(() => {
    const claims = this.claims();
    return claims ? [claims.firstName, claims.lastName].filter(Boolean).join(' ') || claims.username : '';
  });

  constructor(private http: HttpClient) {}

  async initialize(): Promise<void> {
    window.addEventListener('pageshow', event => { if (event.persisted) window.location.reload(); });
    this.keycloak.onAuthLogout = () => this.clearSession();
    this.keycloak.onTokenExpired = () => { void this.accessToken(0).catch(() => this.expireSession()); };
    try {
      this.authenticated.set(await this.keycloak.init({ onLoad: 'check-sso', pkceMethod: 'S256', checkLoginIframe: false }));
      if (this.authenticated()) this.readClaims();
    } catch {
      this.issue.set('Impossible de joindre Keycloak. Réessayez la connexion.');
    } finally {
      this.initialized.set(true);
    }
  }

  private readClaims(): void {
    const token = this.keycloak.tokenParsed;
    if (!token) return;
    this.forumModerator.set(token.realm_access?.roles.includes('MODERATOR') ?? false);
    this.claims.set({
      username: token['preferred_username'] || '', firstName: token['given_name'] || '',
      lastName: token['family_name'] || '', email: token['email'] || '', sub: token.sub || '',
      roles: BUSINESS_ROLES.filter(role => token.realm_access?.roles.includes(role))
    });
  }

  login(returnPath = '/dashboard'): Promise<void> {
    const redirect = new URL(returnPath, window.location.origin);
    const redirectUri = redirect.origin === window.location.origin ? redirect.href : window.location.origin + '/dashboard';
    return this.keycloak.login({ redirectUri });
  }

  async logout(): Promise<void> {
    // The adapter needs its ID token for RP-initiated logout.
    this.profile.set(null);
    this.forumModerator.set(false);
    this.claims.set(null);
    this.authenticated.set(false);
    await this.keycloak.logout({ redirectUri: window.location.origin + '/signed-out' });
  }

  private clearSession(): void {
    this.authenticated.set(false);
    this.profile.set(null);
    this.forumModerator.set(false);
    this.claims.set(null);
  }

  expireSession(): void {
    this.issue.set('Votre session a expiré. Connectez-vous à nouveau.');
    this.keycloak.clearToken();
    this.clearSession();
    // A full navigation clears any private component state and pending responses.
    if (window.location.pathname !== '/signed-out') window.location.replace('/signed-out?expired=1');
  }

  async accessToken(minValidity = 30): Promise<string> {
    if (!this.authenticated()) throw new Error('Session absente');
    if (!this.refreshPromise) {
      this.refreshPromise = this.keycloak.updateToken(minValidity).then(() => {
        this.readClaims();
        if (!this.keycloak.token || !this.authenticated()) throw new Error('Session expirée');
        return this.keycloak.token;
      }).catch(error => {
        this.expireSession();
        throw error;
      }).finally(() => { this.refreshPromise = undefined; });
    }
    return this.refreshPromise!;
  }

  async ensureProfile(): Promise<boolean> {
    if (!this.authenticated()) return false;
    if (this.role()) return true;
    if (!this.profilePromise) {
      this.profilePromise = firstValueFrom(this.http.get<BusinessProfile>(environment.gateway + '/api/users/me'))
        .then(profile => {
          if (!this.authenticated() || profile.keycloakId !== this.claims()?.sub) return false;
          this.profile.set(profile);
          if (!this.role()) this.issue.set('Votre profil MediLink est inactif ou son rôle est incompatible.');
          return !!this.role();
        }).catch(error => {
          this.issue.set(error.status === 404
            ? 'Aucun profil MediLink associé à votre compte. Contactez un administrateur.'
            : 'Impossible de vérifier votre profil MediLink.');
          return false;
        }).finally(() => { this.profilePromise = undefined; });
    }
    return this.profilePromise;
  }

  hasRole(...roles: BusinessRole[]): boolean {
    const role = this.role();
    return role !== null && roles.includes(role);
  }
}
