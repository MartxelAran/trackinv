export type User = { id: number; email: string; displayName: string }
export type AccountStatus = { initialized: boolean; setupConfigured: boolean; registrationEnabled: boolean; sessionIdleSeconds: number; sessionAbsoluteSeconds: number }
export type RegistrationInput = { email: string; displayName: string; password: string }
export type Portfolio = { id: number; name: string; description: string | null; createdAt: string }
export type PortfolioInput = { name: string; description: string }
export type SetupInput = { email: string; password: string; displayName: string; setupToken: string; claimExistingData: boolean }
