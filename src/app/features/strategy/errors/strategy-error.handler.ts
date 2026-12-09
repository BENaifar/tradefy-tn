import { HttpErrorResponse } from '@angular/common/http';
import { StrategyApiError } from '../models/strategy.model';

interface ErrorBody {
  status?: number;
  message?: string;
  path?: string;
  validationErrors?: Record<string, string>;
}

/** Maps a failed strategy request to a message the dashboard can show as written by the server. */
export function toStrategyError(err: unknown): StrategyApiError {
  if (!(err instanceof HttpErrorResponse)) {
    return { kind: 'unknown', status: -1, message: 'Something went wrong with the strategy service.', fieldErrors: {}, path: '' };
  }
  const body = (err.error && typeof err.error === 'object' ? err.error : {}) as ErrorBody;
  const fieldErrors = body.validationErrors ?? {};
  const message = body.message || '';
  const path = body.path ?? err.url ?? '';
  const kind = err.status === 0 ? 'network'
    : err.status === 400 ? 'bad-request'
      : err.status === 401 ? 'unauthorized'
        : err.status === 403 ? 'forbidden'
          : err.status === 404 ? 'not-found'
            : err.status >= 500 ? 'server' : 'unknown';

  const text = err.status === 0 ? "Can't reach the server."
    : err.status === 401 ? 'Your session has expired.'
      : err.status === 403 ? "You don't have access to this."
        : err.status === 404 ? message || 'Strategy or instrument not found.'
          : message || (err.status >= 500 ? 'The server had a problem. Please retry.' : 'The request was refused.');

  return { kind, status: err.status, message: text, fieldErrors, path };
}
