import { Navigate, useLocation } from 'react-router-dom'
import { useAuth } from '../auth/AuthContext.js'

function ProtectedRoute({ children }) {
  const { isAuthenticated, isRestoring } = useAuth()
  const location = useLocation()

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
    return <Navigate to="/login" replace state={{ from: location }} />
  }

  return children
}

export default ProtectedRoute
