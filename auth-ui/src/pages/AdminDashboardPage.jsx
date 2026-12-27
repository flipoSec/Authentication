import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { getAdminDashboard } from '../services/adminService.js'

function getRequestErrorMessage(error) {
  if (error?.response?.status === 403) {
    return 'You do not have permission to view the admin dashboard.'
  }

  const responseMessage = error?.response?.data?.message

  if (typeof responseMessage === 'string' && responseMessage) {
    return responseMessage
  }

  return error?.response
    ? 'Unable to load the admin dashboard.'
    : 'Unable to connect to the server. Please try again.'
}

function AdminDashboardPage() {
  const [greeting, setGreeting] = useState('')
  const [isLoading, setIsLoading] = useState(true)
  const [errorMessage, setErrorMessage] = useState('')
  const [retryCount, setRetryCount] = useState(0)

  useEffect(() => {
    let isActive = true

    async function loadDashboard() {
      setIsLoading(true)
      setErrorMessage('')

      try {
        const response = await getAdminDashboard()

        if (typeof response !== 'string') {
          throw Object.assign(new Error('Invalid dashboard response.'), {
            invalidResponse: true,
          })
        }

        if (isActive) {
          setGreeting(response)
        }
      } catch (error) {
        if (isActive) {
          setErrorMessage(
            error?.invalidResponse
              ? 'The server returned an invalid dashboard response.'
              : getRequestErrorMessage(error),
          )
        }
      } finally {
        if (isActive) {
          setIsLoading(false)
        }
      }
    }

    loadDashboard()

    return () => {
      isActive = false
    }
  }, [retryCount])

  return (
    <main className="login-page">
      <section className="admin-content" aria-labelledby="admin-dashboard-heading">
        <header className="login-header">
          <h1 id="admin-dashboard-heading">Admin Dashboard</h1>
        </header>

        <nav aria-label="Admin navigation" className="page-navigation">
          <Link to="/admin/users">User Management</Link>
          <Link to="/home">Your profile</Link>
        </nav>

        {isLoading && <p role="status">Loading the admin dashboard...</p>}

        {!isLoading && errorMessage && (
          <div aria-live="polite">
            <p className="field-error" role="alert">{errorMessage}</p>
            <button
              className="submit-button"
              onClick={() => setRetryCount((count) => count + 1)}
              type="button"
            >
              Try again
            </button>
          </div>
        )}

        {!isLoading && !errorMessage && <p>{greeting}</p>}
      </section>
    </main>
  )
}

export default AdminDashboardPage
