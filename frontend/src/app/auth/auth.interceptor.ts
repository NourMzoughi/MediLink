import { inject } from '@angular/core';
import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { catchError, from, switchMap, throwError } from 'rxjs';
import { AuthService } from './auth.service';
import { environment } from '../../environments/environment';

export function isGatewayApi(url: string): boolean {
  try {
    const target = new URL(url, window.location.origin);
    const gateway = new URL(environment.gateway);
    return target.origin === gateway.origin && target.pathname.startsWith('/api/');
  } catch {
    return false;
  }
}

export const authInterceptor: HttpInterceptorFn = (request, next) => {
  if (!isGatewayApi(request.url)) return next(request);
  const auth = inject(AuthService);
  if (!auth.authenticated()) return next(request);
  const authorized = (token: string) => request.clone({ setHeaders: { Authorization: 'Bearer ' + token } });
  return from(auth.accessToken()).pipe(
    switchMap(token => next(authorized(token)).pipe(
      catchError(error => {
        if (!(error instanceof HttpErrorResponse) || error.status !== 401) return throwError(() => error);
        return from(auth.accessToken(-1)).pipe(
          switchMap(refreshed => next(authorized(refreshed))),
          catchError(retryError => {
            if (retryError instanceof HttpErrorResponse && retryError.status === 401) auth.expireSession();
            return throwError(() => retryError);
          })
        );
      })
    ))
  );
};
