import axios from 'axios'
import {
  clearAuthTokens,
  getAccessToken,
  getAuthTokens,
  replaceAuthTokens,
} from './authSession.js'

const api = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080',
  headers: {
    'Content-Type': 'application/json',
  },
})

const publicAuthEndpoints = [
  '/api/auth/login',
  '/api/auth/register',
  '/api/auth/forgot-password',
  '/api/auth/reset-password',
  '/api/auth/refresh',
]
const endpointsWithoutRefresh = [...publicAuthEndpoints, '/api/auth/logout']

let refreshPromise = null

function matchesEndpoint(url, endpoints) {
  const requestPath = String(url || '').split('?')[0]
  return endpoints.some((endpoint) => requestPath.endsWith(endpoint))
}

async function refreshTokens(refreshToken) {
  const response = await api.post('/api/auth/refresh', { refreshToken })
  const newTokens = response.data

  if (
    typeof newTokens?.token !== 'string' ||
    !newTokens.token ||
    typeof newTokens.refreshToken !== 'string' ||
    !newTokens.refreshToken
  ) {
    throw Object.assign(
      new Error('The server returned an invalid refresh response.'),
      { invalidRefreshResponse: true },
    )
  }

  if (getAuthTokens()?.refreshToken !== refreshToken) {
    throw new Error('The authentication session changed during token refresh.')
  }

  replaceAuthTokens(newTokens)
  return newTokens
}

api.interceptors.request.use((config) => {
  const accessToken = getAccessToken()

  if (accessToken && !matchesEndpoint(config.url, publicAuthEndpoints)) {
    config.headers = config.headers ?? {}
    config.headers.Authorization = `Bearer ${accessToken}`
  }

  return config
})

api.interceptors.response.use(
  (response) => response,
  async (error) => {
    const originalRequest = error.config

    if (
      error.response?.status !== 401 ||
      !originalRequest ||
      matchesEndpoint(originalRequest.url, endpointsWithoutRefresh)
    ) {
      return Promise.reject(error)
    }

    if (originalRequest._authRetry) {
      clearAuthTokens()
      return Promise.reject(error)
    }

    const currentTokens = getAuthTokens()

    if (!currentTokens?.token || !currentTokens?.refreshToken) {
      clearAuthTokens()
      return Promise.reject(error)
    }

    originalRequest._authRetry = true
    const refreshToken = currentTokens.refreshToken

    if (!refreshPromise) {
      refreshPromise = refreshTokens(refreshToken).finally(() => {
        refreshPromise = null
      })
    }

    try {
      const newTokens = await refreshPromise
      originalRequest.headers = originalRequest.headers ?? {}
      originalRequest.headers.Authorization = `Bearer ${newTokens.token}`
      return api(originalRequest)
    } catch (refreshError) {
      if (
        refreshError.response?.status === 401 &&
        getAuthTokens()?.refreshToken === refreshToken
      ) {
        clearAuthTokens()
      }

      return Promise.reject(refreshError)
    }
  },
)

export default api