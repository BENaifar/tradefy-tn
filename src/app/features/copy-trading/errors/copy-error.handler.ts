import { HttpErrorResponse } from '@angular/common/http';
import { CopyApiError } from '../models/copy-trading.model';

interface ErrorBody {
  status?: number;
  message?: string;
  path?: string;
}

/** Maps a failed copy-trading request to the message the server wrote (409 used for double decisions). */
export function toCopyError(err: unknown): CopyApiError {
  if (!(err instanceof HttpErrorResponse)) {
    return { kind: 'unknown', status: -1, message: 'Something went wrong with copy trading.', path: '' };
  }
  const body = (err.error && typeof err.error === 'object' ? err.error : {}) as ErrorBody;
  const message = body.message || '';
  const kind = err.status === 0 ? 'network'
    : err.status === 400 ? 'bad-request'
      : err.status === 401 ? 'unauthorized'
        : err.status === 403 ? 'forbidden'
          : err.status === 404 ? 'not-found'
            : err.status === 409 ? 'conflict'
              : err.status >= 500 ? 'server' : 'unknown';
  const text = err.status === 0 ? "Can't reach the server."
    : err.status === 401 ? 'Your session has expired.'
      : err.status === 403 ? "You don't have access to this."
        : err.status === 404 ? message || 'Not found.'
          : message || (err.status >= 500 ? 'The server had a problem. Please retry.' : 'The request was refused.');
  return { kind, status: err.status, message: text, path: body.path ?? err.url ?? '' };
}
