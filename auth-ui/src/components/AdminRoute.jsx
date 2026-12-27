import { Link, Navigate, Outlet } from 'react-router-dom'
import { useAuth } from '../auth/AuthContext.js'

function AdminRoute() {
  const {
    isAuthenticated,
    isProfileLoading,
    isRestoring,
    profile,
    profileError,
    refreshProfile,
  } = useAuth()

  if (isRestoring) {
    return (
      <main className="login-page">
        <section className="login-content" aria-live="polite">
          <p role="status">Restoring your session...</p>
        </section>
      </main>
    )
  }

  if (!isAuthenticated) {
    return <Navigate to="/login" replace />
  }

  if (isProfileLoading || (!profile && !profileError)) {
    return (
      <main className="login-page">
        <section className="login-content" aria-live="polite">
          <p role="status">Checking your permissions...</p>
        </section>
      </main>
    )
  }

  if (profileError) {
    return (
      <main className="login-page">
        <section className="login-content" aria-labelledby="admin-access-heading">
          <header className="login-header">
            <h1 id="admin-access-heading">Unable to verify access</h1>
            <p className="field-error" role="alert">{profileError}</p>
          </header>
          <button className="submit-button" onClick={refreshProfile} type="button">
            Try again
          </button>
          <p className="registration-prompt">
            <Link to="/home">Back to your profile</Link>
          </p>
        </section>
      </main>
    )
  }

  if (profile?.role !== 'ADMIN') {
    return <Navigate to="/home" replace />
  }

  return <Outlet />
}

export default AdminRoute
