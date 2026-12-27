import { useState } from 'react'
import { Link } from 'react-router-dom'
import { useAuth } from '../auth/AuthContext.js'

function HomePage() {
  const {
    isProfileLoading: isLoadingProfile,
    logout,
    profile,
    profileError,
    refreshProfile,
  } = useAuth()
  const [isLoggingOut, setIsLoggingOut] = useState(false)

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

        {profile?.role === 'ADMIN' && (
          <nav aria-label="Admin navigation" className="page-navigation">
            <Link to="/admin">Admin Dashboard</Link>
          </nav>
        )}

        {isLoadingProfile && <p role="status">Loading your profile...</p>}

        {!isLoadingProfile && profileError && (
          <div aria-live="polite">
            <p className="field-error" role="alert">{profileError}</p>
            <button
              className="submit-button"
              onClick={refreshProfile}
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
