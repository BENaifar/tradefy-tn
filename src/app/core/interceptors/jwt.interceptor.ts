import { Injectable } from '@angular/core';
import {
  HttpRequest,
  HttpHandler,
  HttpEvent,
  HttpInterceptor,
  HttpErrorResponse
} from '@angular/common/http';
import { Observable, catchError, finalize, shareReplay, switchMap, throwError } from 'rxjs';
import { Router } from '@angular/router';
import { AuthService } from '../services/auth.service';

@Injectable()
export class JwtInterceptor implements HttpInterceptor {
  private refreshInFlight$: Observable<string> | null = null;
  private logoutRedirectInProgress = false;

  constructor(private authService: AuthService, private router: Router) {}

  intercept(request: HttpRequest<unknown>, next: HttpHandler): Observable<HttpEvent<unknown>> {
    if (this.isPublicAuthRequest(request.url)) {
      return next.handle(request);
    }

    const token = this.authService.getToken();

    // If the access token is absent/expired/expiring soon and we hold a valid refresh token,
    // renew proactively before dispatching the API call to avoid spurious 401 errors.
    if ((!this.authService.hasValidAccessToken() || this.authService.isTokenExpiringSoon())
        && this.authService.hasValidRefreshToken()) {
      return this.refreshAndReplay(request, next, true);
    }

    const authReq = token ? this.attachBearerToken(request, token) : request;
    return this.sendWithAuthRetry(authReq, next, false);
  }

  private sendWithAuthRetry(
    request: HttpRequest<unknown>,
    next: HttpHandler,
    hasRetriedAfterRefresh: boolean
  ): Observable<HttpEvent<unknown>> {
    return next.handle(request).pipe(
      catchError((error: HttpErrorResponse) => {
        if (error.status !== 401) {
          // Never log out on network outages (status 0), forbidden (403), not found (404), or server 5xx errors.
          return throwError(() => error);
        }

        if (!hasRetriedAfterRefresh && this.authService.hasValidRefreshToken()) {
          return this.refreshAndReplay(request, next, true);
        }

        this.handleSessionExpired();
        return throwError(() => error);
      })
    );
  }

  private refreshAndReplay(
    originalRequest: HttpRequest<unknown>,
    next: HttpHandler,
    markAsRetried: boolean
  ): Observable<HttpEvent<unknown>> {
    return this.getOrStartRefresh$().pipe(
      switchMap((newAccessToken: string) => {
        const cloned = this.attachBearerToken(originalRequest, newAccessToken);
        return this.sendWithAuthRetry(cloned, next, markAsRetried);
      }),
      catchError((refreshErr) => {
        this.handleSessionExpired();
        return throwError(() => refreshErr);
      })
    );
  }

  private getOrStartRefresh$(): Observable<string> {
    if (!this.refreshInFlight$) {
      this.refreshInFlight$ = this.authService.refreshAccessToken().pipe(
        finalize(() => {
          this.refreshInFlight$ = null;
        }),
        shareReplay(1)
      );
    }
    return this.refreshInFlight$;
  }

  private attachBearerToken(request: HttpRequest<unknown>, token: string): HttpRequest<unknown> {
    return request.clone({
      setHeaders: {
        Authorization: `Bearer ${token}`
      }
    });
  }

  private isPublicAuthRequest(url: string): boolean {
    return (
      url.includes('/api/auth/login') ||
      url.includes('/api/auth/register') ||
      url.includes('/api/auth/refresh') ||
      url.includes('/api/auth/forgot-password') ||
      url.includes('/api/auth/reset-password') ||
      url.includes('/api/auth/logout')
    );
  }

  private handleSessionExpired(): void {
    this.authService.logout(false);

    if (this.logoutRedirectInProgress || this.router.url.startsWith('/login')) {
      return;
    }

    this.logoutRedirectInProgress = true;
    const returnUrl = this.router.url && !this.router.url.startsWith('/login')
      ? this.router.url
      : '/learning';

    this.router
      .navigate(['/login'], {
        queryParams: {
          sessionExpired: 'true',
          returnUrl
        }
      })
      .finally(() => {
        this.logoutRedirectInProgress = false;
      });
  }
}
