import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { getAdminUsers } from '../services/adminService.js'

function getRequestErrorMessage(error) {
  if (error?.response?.status === 403) {
    return 'You do not have permission to view users.'
  }

  const responseMessage = error?.response?.data?.message

  if (typeof responseMessage === 'string' && responseMessage) {
    return responseMessage
  }

  return error?.response
    ? 'Unable to load users.'
    : 'Unable to connect to the server. Please try again.'
}

function AdminUsersPage() {
  const [users, setUsers] = useState([])
  const [isLoading, setIsLoading] = useState(true)
  const [errorMessage, setErrorMessage] = useState('')
  const [retryCount, setRetryCount] = useState(0)

  useEffect(() => {
    let isActive = true

    async function loadUsers() {
      setIsLoading(true)
      setErrorMessage('')

      try {
        const response = await getAdminUsers()

        if (!Array.isArray(response)) {
          throw Object.assign(new Error('Invalid user list response.'), {
            invalidResponse: true,
          })
        }

        if (isActive) {
          setUsers(response)
        }
      } catch (error) {
        if (isActive) {
          setErrorMessage(
            error?.invalidResponse
              ? 'The server returned an invalid user list.'
              : getRequestErrorMessage(error),
          )
        }
      } finally {
        if (isActive) {
          setIsLoading(false)
        }
      }
    }

    loadUsers()

    return () => {
      isActive = false
    }
  }, [retryCount])

  return (
    <main className="login-page">
      <section className="admin-content" aria-labelledby="users-heading">
        <header className="login-header">
          <h1 id="users-heading">User Management</h1>
          <p>View user accounts and manage them from their details page.</p>
        </header>

        <nav aria-label="Admin navigation" className="page-navigation">
          <Link to="/admin">Admin Dashboard</Link>
          <Link to="/home">Your profile</Link>
        </nav>

        <section className="admin-section" aria-labelledby="user-list-heading">
          <h2 id="user-list-heading">Users</h2>

          {isLoading && <p role="status">Loading users...</p>}

          {!isLoading && errorMessage && (
            <div aria-live="polite">
              <p className="field-error" role="alert">{errorMessage}</p>
              <button
                className="secondary-button"
                onClick={() => setRetryCount((count) => count + 1)}
                type="button"
              >
                Try again
              </button>
            </div>
          )}

          {!isLoading && !errorMessage && users.length === 0 && (
            <p>No users found.</p>
          )}

          {!isLoading && !errorMessage && users.length > 0 && (
            <div className="admin-table-wrap">
              <table className="admin-users-table">
                <thead>
                  <tr>
                    <th scope="col">ID</th>
                    <th scope="col">Name</th>
                    <th scope="col">Email</th>
                    <th scope="col">Actions</th>
                  </tr>
                </thead>
                <tbody>
                  {users.map((user) => (
                    <tr key={user.id}>
                      <td>{user.id}</td>
                      <td>{user.name}</td>
                      <td>{user.email}</td>
                      <td>
                        <Link
                          className="secondary-button"
                          to={`/admin/users/${encodeURIComponent(user.id)}`}
                        >
                          View details
                        </Link>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </section>
      </section>
    </main>
  )
}

export default AdminUsersPage
