import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { AuthService, BusinessRole } from './auth.service';

export function permitted(role: BusinessRole | null, allowed: readonly BusinessRole[]): boolean {
  return role !== null && (allowed.length === 0 || allowed.includes(role));
}

export const authGuard: CanActivateFn = async (route, state) => {
  const auth = inject(AuthService);
  const router = inject(Router);
  if (!auth.authenticated()) {
    if (auth.issue()) return router.createUrlTree(['/signed-out']);
    await auth.login(state.url);
    return false;
  }
  if (!await auth.ensureProfile()) return router.createUrlTree(['/forbidden']);
  return permitted(auth.role(), route.data['roles'] || []) || router.createUrlTree(['/forbidden']);
};
