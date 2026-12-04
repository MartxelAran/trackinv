import api from './apiClient'
import { refreshCsrf } from './accountService'

export type SecurityStatus = { emailVerified: boolean; mfaEnabled: boolean; mfaAvailable: boolean; recoveryCodesRemaining: number }
export type Enrollment = { secret: string; issuer: string; account: string }
export async function securityStatus() { return (await api.get<SecurityStatus>('/auth/security')).data }
async function post<T>(path: string, input: unknown) { await refreshCsrf(); return (await api.post<T>(`/auth/${path}`, input)).data }
export function verifyEmail(token: string) { return post<void>('verify-email', { token }) }
export function resendVerification(email: string) { return post<void>('resend-verification', { email }) }
export function enrollMfa(password: string) { return post<Enrollment>('mfa/enroll', { password }) }
export function enableMfa(code: string) { return post<{ codes: string[] }>('mfa/enable', { code }) }
export function disableMfa(password: string, code: string) { return post<void>('mfa/disable', { password, code }) }
export function regenerateCodes(password: string, code: string) { return post<{ codes: string[] }>('mfa/recovery-codes', { password, code }) }
