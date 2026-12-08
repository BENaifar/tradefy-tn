import { environment } from '../../../environments/environment';

/**
 * Base URL of the Actuarial API (Spring Boot), derived from the shared Tradefy
 * environment so the module follows the platform backend (port 8082 in dev).
 */
export const ACTUARIAL_API_URL = `${environment.apiUrl}/actuarial`;
