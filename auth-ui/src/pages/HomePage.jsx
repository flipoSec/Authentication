import { useEffect, useState } from 'react'
import { useAuth } from '../auth/AuthContext.js'
import { getProfile } from '../services/authService.js'

function HomePage() {
  const { logout } = useAuth()
  const [profile, setProfile] = useState(null)
  const [isLoadingProfile, setIsLoadingProfile] = useState(true)
  const [profileError, setProfileError] = useState('')
  const [retryCount, setRetryCount] = useState(0)
  const [isLoggingOut, setIsLoggingOut] = useState(false)

  useEffect(() => {
    let isActive = true

    async function loadProfile() {
      setIsLoadingProfile(true)
      setProfileError('')

      try {
        const userProfile = await getProfile()

        if (isActive) {
          setProfile(userProfile)
        }
      } catch (error) {
        if (isActive) {
          const responseMessage = error?.response?.data?.message
          const fallbackMessage = error?.response
            ? 'Unable to load your profile.'
            : 'Unable to connect to the server. Please try again.'

          setProfileError(
            typeof responseMessage === 'string' && responseMessage
              ? responseMessage
              : fallbackMessage,
          )
        }
      } finally {
        if (isActive) {
          setIsLoadingProfile(false)
        }
      }
    }

    loadProfile()

    return () => {
      isActive = false
    }
  }, [retryCount])

  async function handleLogout() {
    setIsLoggingOut(true)
    await logout()
  }

  return (
    <main className="login-page">
      <section className="login-content" aria-labelledby="home-heading">
        <header className="login-header">
          <h1 id="home-heading">Your profile</h1>
          <p>Your account details.</p>
        </header>

        {isLoadingProfile && <p role="status">Loading your profile...</p>}

        {!isLoadingProfile && profileError && (
          <div aria-live="polite">
            <p className="field-error" role="alert">{profileError}</p>
            <button
              className="submit-button"
              onClick={() => setRetryCount((count) => count + 1)}
              type="button"
            >
              Try again
            </button>
          </div>
        )}

        {!isLoadingProfile && profile && (
          <dl className="profile-details">
            <div>
              <dt>Name</dt>
              <dd>{profile.name}</dd>
            </div>
            <div>
              <dt>Email</dt>
              <dd>{profile.email}</dd>
            </div>
          </dl>
        )}

        <button
          className="submit-button"
          disabled={isLoggingOut}
          onClick={handleLogout}
          type="button"
        >
          {isLoggingOut ? 'Signing out...' : 'Log out'}
        </button>
      </section>
    </main>
  )
}

export default HomePage
