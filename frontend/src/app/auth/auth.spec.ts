import { TestBed } from '@angular/core/testing';
import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { AuthService } from './auth.service';
import { authInterceptor, isGatewayApi } from './auth.interceptor';
import { permitted } from './auth.guard';

describe('MediLink authorization', () => {
  it('enforces role-specific routes', () => {
    expect(permitted('ADMIN', ['ADMIN'])).toBeTrue();
    expect(permitted('PATIENT', ['ADMIN'])).toBeFalse();
    expect(permitted(null, [])).toBeFalse();
    expect(permitted('VOLUNTEER', ['PATIENT', 'VOLUNTEER'])).toBeTrue();
  });
  it('allows only Gateway API destinations', () => {
    expect(isGatewayApi('http://localhost:9000/api/events')).toBeTrue();
    expect(isGatewayApi('http://localhost:9000.evil.invalid/api/events')).toBeFalse();
    expect(isGatewayApi('http://localhost.evil.invalid:9000/api/events')).toBeFalse();
    expect(isGatewayApi('http://localhost:8180/realms/medilink')).toBeFalse();
    expect(isGatewayApi('/assets/icon.svg')).toBeFalse();
    expect(isGatewayApi('http://localhost:9000/actuator/health')).toBeFalse();
  });
});

describe('JWT HTTP interceptor', () => {
  let client: HttpClient;
  let http: HttpTestingController;
  const auth = {
    authenticated: () => true,
    accessToken: jasmine.createSpy('accessToken'),
    expireSession: jasmine.createSpy('expireSession')
  };
  beforeEach(() => {
    auth.accessToken.calls.reset();
    auth.expireSession.calls.reset();
    auth.accessToken.and.returnValue(Promise.resolve('fake-test-token'));
    TestBed.configureTestingModule({ providers: [
      { provide: AuthService, useValue: auth },
      provideHttpClient(withInterceptors([authInterceptor])), provideHttpClientTesting()
    ] });
    client = TestBed.inject(HttpClient);
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => http.verify());

  it('attaches the token only to Gateway and preserves existing headers', async () => {
    client.get('http://localhost:9000/api/events', { headers: { 'X-Test': 'preserved' } }).subscribe();
    await Promise.resolve();
    const request = http.expectOne('http://localhost:9000/api/events');
    expect(request.request.headers.get('Authorization')).toBe('Bearer fake-test-token');
    expect(request.request.headers.get('X-Test')).toBe('preserved');
    request.flush([]);
    client.get('https://outside.invalid/api/events').subscribe();
    const external = http.expectOne('https://outside.invalid/api/events');
    expect(external.request.headers.has('Authorization')).toBeFalse();
    external.flush([]);
  });

  it('refreshes once after 401 and preserves a 403 session', async () => {
    client.get('http://localhost:9000/api/events').subscribe({ error: () => {} });
    await Promise.resolve();
    http.expectOne('http://localhost:9000/api/events').flush({}, { status: 401, statusText: 'Unauthorized' });
    await Promise.resolve();
    const retry = http.expectOne('http://localhost:9000/api/events');
    expect(auth.accessToken).toHaveBeenCalledWith(-1);
    retry.flush({}, { status: 403, statusText: 'Forbidden' });
    expect(auth.accessToken).toHaveBeenCalledTimes(2);
    expect(auth.expireSession).not.toHaveBeenCalled();
  });

  it('does not refresh or log out on an initial 403', async () => {
    client.get('http://localhost:9000/api/events').subscribe({ error: () => {} });
    await Promise.resolve();
    http.expectOne('http://localhost:9000/api/events').flush({}, { status: 403, statusText: 'Forbidden' });
    expect(auth.accessToken).toHaveBeenCalledTimes(1);
    expect(auth.expireSession).not.toHaveBeenCalled();
  });
});

describe('AuthService renewal', () => {
  it('shares simultaneous token renewals', async () => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    const auth = TestBed.inject(AuthService);
    const adapter = (auth as unknown as { keycloak: { updateToken: (n: number) => Promise<boolean>; token: string; tokenParsed: object } }).keycloak;
    auth.authenticated.set(true);
    adapter.token = 'fake-test-token';
    adapter.tokenParsed = { sub: 'mock-subject', realm_access: { roles: ['PATIENT'] } };
    const refresh = spyOn(adapter, 'updateToken').and.resolveTo(true);
    const results = await Promise.all([auth.accessToken(), auth.accessToken()]);
    expect(refresh).toHaveBeenCalledTimes(1);
    expect(results).toEqual(['fake-test-token', 'fake-test-token']);
  });
});
