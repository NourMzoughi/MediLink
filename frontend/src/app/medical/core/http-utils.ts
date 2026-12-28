import { HttpErrorResponse, HttpParams, HttpResponse } from '@angular/common/http';

/** Builds HttpParams, skipping empty values (so the backend ignores unset filters). */
export function toParams(query: Record<string, unknown>): HttpParams {
  let params = new HttpParams();
  Object.entries(query).forEach(([key, value]) => {
    if (value !== null && value !== undefined && value !== '') {
      params = params.set(key, String(value));
    }
  });
  return params;
}

/** Saves a blob response as a file, using the name sent by the server when available. */
export function saveBlob(response: HttpResponse<Blob>, fallbackName: string): void {
  const disposition = response.headers.get('Content-Disposition') ?? '';
  const encoded = /(?:^|;)\s*filename\*=UTF-8''([^;]+)/i.exec(disposition);
  const plain = /(?:^|;)\s*filename="([^"]+)"/i.exec(disposition);
  let name = plain?.[1] ?? fallbackName;
  if (encoded) {
    try { name = decodeURIComponent(encoded[1].trim()); }
    catch { name = fallbackName; }
  }
  const url = URL.createObjectURL(response.body as Blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = name;
  a.click();
  URL.revokeObjectURL(url);
}

/** Human readable error from the backend ApiError format. */
export function errorMessage(err: unknown): string {
  if (err instanceof HttpErrorResponse) {
    if (err.status === 0) return 'Server unreachable. Is the gateway / service running?';
    const body = err.error;
    if (body?.fieldErrors) {
      return Object.entries(body.fieldErrors).map(([f, m]) => `${f}: ${m}`).join(' · ');
    }
    return body?.message ?? `Error ${err.status}`;
  }
  return 'Unexpected error';
}
