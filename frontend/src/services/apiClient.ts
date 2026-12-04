import axios from 'axios'

const apiClient = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL ?? '/api',
  withCredentials: true,
})

apiClient.interceptors.response.use((response) => response, (error: unknown) => {
  const protectedAuth = axios.isAxiosError(error) && /^\/auth\/(security|mfa\/(enroll|enable|disable|recovery-codes))$/.test(error.config?.url ?? '')
  if (axios.isAxiosError(error) && error.response?.status === 401 && (!error.config?.url?.startsWith('/auth/') || protectedAuth)) {
    window.dispatchEvent(new Event('trackinv:session-expired'))
  }
  return Promise.reject(error)
})

export default apiClient
