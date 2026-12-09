import { Injectable, OnDestroy } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { BehaviorSubject, Observable, catchError, map, of, tap, throwError } from 'rxjs';
import { environment } from '../../../environments/environment';
import {
  ApiResponse,
  AuthResponse,
  ForgotPasswordRequest,
  LoginRequest,
  RegisterRequest,
  ResetPasswordRequest,
  User
} from '../models/user.model';

@Injectable({
  providedIn: 'root'
})
export class AuthService implements OnDestroy {
  private readonly apiUrl = `${environment.apiUrl}/auth`;
  private readonly TOKEN_KEY = 'tradex_token';
  private readonly REFRESH_TOKEN_KEY = 'tradex_refresh_token';
  private readonly USER_KEY = 'tradex_user';

  private currentUserSubject = new BehaviorSubject<User | null>(this.getStoredUser());
  public currentUser$ = this.currentUserSubject.asObservable();

  private readonly storageListener = (event: StorageEvent): void => {
    if (event.key === this.TOKEN_KEY || event.key === this.USER_KEY || event.key === this.REFRESH_TOKEN_KEY) {
      if (!this.getToken() && !this.getRefreshToken()) {
        this.currentUserSubject.next(null);
      } else {
        this.currentUserSubject.next(this.getStoredUser());
      }
    }
  };

  constructor(private http: HttpClient) {
    if (typeof window !== 'undefined') {
      window.addEventListener('storage', this.storageListener);
    }
  }

  ngOnDestroy(): void {
    if (typeof window !== 'undefined') {
      window.removeEventListener('storage', this.storageListener);
    }
  }

  public get currentUserValue(): User | null {
    return this.currentUserSubject.value;
  }

  public getToken(): string | null {
    return sessionStorage.getItem(this.TOKEN_KEY);
  }

  public getRefreshToken(): string | null {
    return sessionStorage.getItem(this.REFRESH_TOKEN_KEY);
  }

  public hasValidAccessToken(): boolean {
    return this.isJwtValid(this.getToken());
  }

  public hasValidRefreshToken(): boolean {
    return this.isJwtValid(this.getRefreshToken());
  }

  public isTokenExpiringSoon(bufferSeconds = 90): boolean {
    const token = this.getToken();
    if (!token) {
      return true;
    }
    const payload = this.decodeJwtPayload(token);
    if (!payload?.exp) {
      return false;
    }
    return Date.now() + bufferSeconds * 1000 >= payload.exp * 1000;
  }

  public isLoggedIn(): boolean {
    if (this.hasValidAccessToken()) {
      return true;
    }
    if (this.hasValidRefreshToken()) {
      return true;
    }
    if (this.getToken() || this.getRefreshToken() || sessionStorage.getItem(this.USER_KEY)) {
      this.clearSessionStorage();
    }
    return false;
  }

  public isAdmin(): boolean {
    return this.currentUserValue?.role === 'ROLE_ADMIN';
  }

  register(data: RegisterRequest): Observable<ApiResponse<User>> {
    return this.http.post<ApiResponse<User>>(`${this.apiUrl}/register`, data);
  }

  login(credentials: LoginRequest): Observable<ApiResponse<AuthResponse>> {
    return this.http.post<ApiResponse<AuthResponse>>(`${this.apiUrl}/login`, credentials).pipe(
      tap((response) => {
        if (response && response.data) {
          this.storeAuthSession(response.data);
        }
      })
    );
  }

  refreshAccessToken(): Observable<string> {
    const refreshToken = this.getRefreshToken();
    if (!refreshToken || !this.isJwtValid(refreshToken)) {
      return throwError(() => new Error('No valid refresh token available.'));
    }

    return this.http
      .post<ApiResponse<AuthResponse>>(`${this.apiUrl}/refresh`, { refreshToken })
      .pipe(
        tap((response) => {
          if (response && response.data && response.data.token) {
            this.storeAuthSession(response.data);
          }
        }),
        map((response) => {
          const newToken = response?.data?.token;
          if (!newToken) {
            throw new Error('Refresh response did not contain a valid access token.');
          }
          return newToken;
        })
      );
  }

  forgotPassword(data: ForgotPasswordRequest): Observable<ApiResponse<void>> {
    return this.http.post<ApiResponse<void>>(`${this.apiUrl}/forgot-password`, data);
  }

  resetPassword(data: ResetPasswordRequest): Observable<ApiResponse<void>> {
    return this.http.post<ApiResponse<void>>(`${this.apiUrl}/reset-password`, data);
  }

  updateStoredUser(user: User): void {
    sessionStorage.setItem(this.USER_KEY, JSON.stringify(user));
    this.currentUserSubject.next(user);
  }

  logout(notifyServer = false): void {
    const token = this.getToken();
    this.clearSessionStorage();

    if (notifyServer && token) {
      this.http
        .post<ApiResponse<void>>(`${this.apiUrl}/logout`, {})
        .pipe(catchError(() => of(null)))
        .subscribe();
    }
  }

  private storeAuthSession(authData: AuthResponse): void {
    sessionStorage.setItem(this.TOKEN_KEY, authData.token);
    if (authData.refreshToken) {
      sessionStorage.setItem(this.REFRESH_TOKEN_KEY, authData.refreshToken);
    }
    if (authData.user) {
      sessionStorage.setItem(this.USER_KEY, JSON.stringify(authData.user));
      this.currentUserSubject.next(authData.user);
    }
  }

  private clearSessionStorage(): void {
    sessionStorage.removeItem(this.TOKEN_KEY);
    sessionStorage.removeItem(this.REFRESH_TOKEN_KEY);
    sessionStorage.removeItem(this.USER_KEY);
    this.currentUserSubject.next(null);
  }

  private isJwtValid(token: string | null): boolean {
    if (!token) {
      return false;
    }
    const payload = this.decodeJwtPayload(token);
    if (!payload) {
      return false;
    }
    if (payload.exp && Date.now() >= payload.exp * 1000) {
      return false;
    }
    return true;
  }

  private decodeJwtPayload(token: string): any | null {
    try {
      const parts = token.split('.');
      if (parts.length !== 3) {
        return null;
      }
      const base64 = parts[1].replace(/-/g, '+').replace(/_/g, '/');
      const jsonPayload = decodeURIComponent(
        atob(base64)
          .split('')
          .map((c) => '%' + ('00' + c.charCodeAt(0).toString(16)).slice(-2))
          .join('')
      );
      return JSON.parse(jsonPayload);
    } catch {
      return null;
    }
  }

  private getStoredUser(): User | null {
    const raw = sessionStorage.getItem(this.USER_KEY);
    if (!raw) return null;
    try {
      return JSON.parse(raw);
    } catch {
      return null;
    }
  }
}
