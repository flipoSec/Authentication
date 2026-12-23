import { useEffect, useRef, useSyncExternalStore } from 'react'
import { useNavigate } from 'react-router-dom'
import { AuthContext } from './AuthContext.js'
import { login as loginRequest, logout as logoutRequest } from '../services/authService.js'
import {
  clearAuthTokens,
  getAuthSessionSnapshot,
  getAuthTokens,
  replaceAuthTokens,
  restoreAuthTokens,
  saveAuthTokens,
  subscribeToAuthSession,
} from '../services/authSession.js'

export function AuthProvider({ children }) {
  const navigate = useNavigate()
  const { tokens, isRestoring } = useSyncExternalStore(
    subscribeToAuthSession,
    getAuthSessionSnapshot,
    getAuthSessionSnapshot,
  )
  const wasAuthenticated = useRef(false)
  const isAuthenticated = Boolean(tokens?.token && tokens?.refreshToken)

  useEffect(() => {
    restoreAuthTokens()
  }, [])

  useEffect(() => {
    if (wasAuthenticated.current && !isAuthenticated) {
      navigate('/login', { replace: true })
    }

    wasAuthenticated.current = isAuthenticated
  }, [isAuthenticated, navigate])

  async function login(email, password, rememberMe) {
    const response = await loginRequest(email, password)
    saveAuthTokens(response, rememberMe)
    return response
  }

  async function logout() {
    const currentTokens = getAuthTokens()

    try {
      if (currentTokens?.token && currentTokens?.refreshToken) {
        await logoutRequest(currentTokens.refreshToken)
      }
    } catch (error) {
      console.error('Unable to revoke the session on the server during logout.', error)
    } finally {
      clearAuthTokens()
    }
  }

  return (
    <AuthContext.Provider
      value={{
        isAuthenticated,
        isRestoring,
        login,
        logout,
        restoreSession: restoreAuthTokens,
        tokens,
        updateTokens: replaceAuthTokens,
      }}
    >
      {children}
    </AuthContext.Provider>
  )
}
