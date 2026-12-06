import { Component, OnInit } from '@angular/core';
import { FormBuilder, FormGroup, Validators } from '@angular/forms';
import { Router, ActivatedRoute } from '@angular/router';
import { AuthService } from '../../../core/services/auth.service';

@Component({
  selector: 'app-login',
  templateUrl: './login.component.html',
  styleUrls: ['./login.component.scss']
})
export class LoginComponent implements OnInit {
  loginForm!: FormGroup;
  loading = false;
  showPassword = false;
  errorMessage = '';
  sessionExpired = false;
  returnUrl = '';

  constructor(
    private fb: FormBuilder,
    private authService: AuthService,
    private router: Router,
    private route: ActivatedRoute
  ) {}

  ngOnInit(): void {
    this.returnUrl = this.route.snapshot.queryParams['returnUrl'] || '';
    this.sessionExpired = this.route.snapshot.queryParams['sessionExpired'] === 'true';

    this.loginForm = this.fb.group({
      email: ['', [Validators.required, Validators.email]],
      password: ['', [Validators.required]]
    });

    if (this.authService.isLoggedIn() && !this.sessionExpired) {
      this.navigateAfterLogin();
    }
  }

  fillCredentials(email: string, pass = ''): void {
    this.errorMessage = '';
    this.loginForm.patchValue({ email, password: pass });
  }

  togglePasswordVisibility(): void {
    this.showPassword = !this.showPassword;
  }

  onSubmit(): void {
    const email = String(this.loginForm.value.email || '').trim().toLowerCase();
    if (email !== this.loginForm.value.email) {
      this.loginForm.patchValue({ email }, { emitEvent: false });
      this.loginForm.get('email')?.updateValueAndValidity({ emitEvent: false });
    }

    if (this.loginForm.invalid) {
      this.loginForm.markAllAsTouched();
      return;
    }

    this.loading = true;
    this.errorMessage = '';

    const password = String(this.loginForm.value.password || '');

    this.authService.login({ email, password }).subscribe({
      next: () => {
        this.loading = false;
        this.sessionExpired = false;
        this.navigateAfterLogin();
      },
      error: (err) => {
        this.loading = false;
        if (err?.status === 0) {
          this.errorMessage = 'Impossible de joindre le serveur backend. Vérifiez que Tradefy API est démarrée puis réessayez.';
        } else if (err?.status === 401) {
          this.errorMessage = err?.error?.message || 'Identifiants invalides. Vérifiez votre email et votre mot de passe.';
        } else if (err?.status === 403) {
          this.errorMessage = err?.error?.message || 'Accès refusé : compte désactivé ou verrouillé.';
        } else if (err?.status >= 500) {
          this.errorMessage = err?.error?.message || 'Erreur interne du serveur. Veuillez réessayer.';
        } else {
          this.errorMessage = err?.error?.message || 'Authentication failed. Please verify your credentials.';
        }
      }
    });
  }

  private navigateAfterLogin(): void {
    const safeReturnUrl =
      this.returnUrl && this.returnUrl.startsWith('/') && !this.returnUrl.startsWith('//') && !this.returnUrl.startsWith('/login')
        ? this.returnUrl
        : null;
    const defaultTarget = this.authService.isAdmin() ? '/admin' : '/dashboard';
    this.router.navigateByUrl(safeReturnUrl || defaultTarget);
  }
}

