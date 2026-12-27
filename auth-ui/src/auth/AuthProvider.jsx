import { useEffect, useRef, useState, useSyncExternalStore } from 'react'
import { useNavigate } from 'react-router-dom'
import { AuthContext } from './AuthContext.js'
import {
  getProfile,
  login as loginRequest,
  logout as logoutRequest,
} from '../services/authService.js'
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
  const [profile, setProfile] = useState(null)
  const [isProfileLoading, setIsProfileLoading] = useState(true)
  const [profileError, setProfileError] = useState('')
  const [profileRequestCount, setProfileRequestCount] = useState(0)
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

  useEffect(() => {
    if (isRestoring || !isAuthenticated) {
      return undefined
    }

    let isActive = true

    async function loadProfile() {
      setIsProfileLoading(true)
      setProfileError('')

      try {
        const userProfile = await getProfile()

        if (!['USER', 'ADMIN'].includes(userProfile?.role)) {
          throw Object.assign(new Error('The server returned an invalid profile.'), {
            invalidProfileResponse: true,
          })
        }

        if (isActive) {
          setProfile(userProfile)
        }
      } catch (error) {
        if (isActive) {
          const responseMessage = error?.response?.data?.message
          const fallbackMessage = error?.invalidProfileResponse
            ? 'Unable to verify your account role.'
            : error?.response
              ? 'Unable to load your profile.'
              : 'Unable to connect to the server. Please try again.'

          setProfile(null)
          setProfileError(
            typeof responseMessage === 'string' && responseMessage
              ? responseMessage
              : fallbackMessage,
          )
        }
      } finally {
        if (isActive) {
          setIsProfileLoading(false)
        }
      }
    }

    loadProfile()

    return () => {
      isActive = false
    }
  }, [isAuthenticated, isRestoring, profileRequestCount])

  async function login(email, password, rememberMe) {
    setProfile(null)
    setProfileError('')
    setIsProfileLoading(true)

    try {
      const response = await loginRequest(email, password)
      saveAuthTokens(response, rememberMe)
      setProfileRequestCount((count) => count + 1)
      return response
    } catch (error) {
      setIsProfileLoading(false)
      throw error
    }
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
      setProfile(null)
      setProfileError('')
      setIsProfileLoading(false)
    }
  }

  function refreshProfile() {
    setProfileRequestCount((count) => count + 1)
  }

  return (
    <AuthContext.Provider
      value={{
        isAuthenticated,
        isRestoring,
        isProfileLoading: isAuthenticated && isProfileLoading,
        login,
        logout,
        profile: isAuthenticated ? profile : null,
        profileError: isAuthenticated ? profileError : '',
        refreshProfile,
        restoreSession: restoreAuthTokens,
        tokens,
        updateTokens: replaceAuthTokens,
      }}
    >
      {children}
    </AuthContext.Provider>
  )
}
