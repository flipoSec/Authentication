import { useEffect, useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import PasswordField from '../components/PasswordField.jsx'
import {
  deleteAdminUser,
  getAdminUser,
  getAdminUsers,
  updateAdminUser,
} from '../services/adminService.js'

const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/

function getEmailError(email) {
  const trimmedEmail = email.trim()

  if (!trimmedEmail) {
    return 'Enter an email address.'
  }

  if (!EMAIL_PATTERN.test(trimmedEmail)) {
    return 'Enter a valid email address.'
  }

  return ''
}

function getRequestErrorMessage(error, fallback) {
  if (error?.response?.status === 403) {
    return 'You do not have permission to manage users.'
  }

  if (error?.response?.status === 404) {
    return 'The requested user was not found.'
  }

  const responseMessage = error?.response?.data?.message

  if (typeof responseMessage === 'string' && responseMessage) {
    return responseMessage
  }

  return error?.response
    ? fallback
    : 'Unable to connect to the server. Please try again.'
}

function AdminUsersPage() {
  const [users, setUsers] = useState([])
  const [isLoadingUsers, setIsLoadingUsers] = useState(true)
  const [usersError, setUsersError] = useState('')
  const [usersRetryCount, setUsersRetryCount] = useState(0)
  const [selectedUser, setSelectedUser] = useState(null)
  const [isLoadingDetails, setIsLoadingDetails] = useState(false)
  const [detailsError, setDetailsError] = useState('')
  const [isEditing, setIsEditing] = useState(false)
  const [name, setName] = useState('')
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [nameTouched, setNameTouched] = useState(false)
  const [emailTouched, setEmailTouched] = useState(false)
  const [passwordTouched, setPasswordTouched] = useState(false)
  const [submitted, setSubmitted] = useState(false)
  const [isUpdating, setIsUpdating] = useState(false)
  const [isDeleting, setIsDeleting] = useState(false)
  const [actionError, setActionError] = useState('')
  const [successMessage, setSuccessMessage] = useState('')
  const nameInputRef = useRef(null)
  const emailInputRef = useRef(null)
  const passwordInputRef = useRef(null)
  const isUpdatingRef = useRef(false)
  const isDeletingRef = useRef(false)

  const nameError =
    (submitted || nameTouched) && !name.trim() && 'Enter a name.'
  const emailError =
    (submitted || emailTouched) && getEmailError(email)
  const passwordError =
    (submitted || passwordTouched) &&
    (!password
      ? 'Enter a new password.'
      : password.length < 10
        ? 'Password must contain at least 10 characters.'
        : '')

  useEffect(() => {
    let isActive = true

    async function loadUsers() {
      setIsLoadingUsers(true)
      setUsersError('')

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
          setUsersError(
            error?.invalidResponse
              ? 'The server returned an invalid user list.'
              : getRequestErrorMessage(error, 'Unable to load users.'),
          )
        }
      } finally {
        if (isActive) {
          setIsLoadingUsers(false)
        }
      }
    }

    loadUsers()

    return () => {
      isActive = false
    }
  }, [usersRetryCount])

  async function handleViewUser(userId) {
    setSelectedUser(null)
    setIsEditing(false)
    setDetailsError('')
    setActionError('')
    setSuccessMessage('')
    setIsLoadingDetails(true)

    try {
      const user = await getAdminUser(userId)
      setSelectedUser(user)
    } catch (error) {
      setDetailsError(getRequestErrorMessage(error, 'Unable to load this user.'))
    } finally {
      setIsLoadingDetails(false)
    }
  }

  function handleEdit() {
    setName(selectedUser.name || '')
    setEmail(selectedUser.email || '')
    setPassword('')
    setNameTouched(false)
    setEmailTouched(false)
    setPasswordTouched(false)
    setSubmitted(false)
    setActionError('')
    setSuccessMessage('')
    setIsEditing(true)
  }

  function handleCancelEdit() {
    setIsEditing(false)
    setPassword('')
    setActionError('')
    setSubmitted(false)
  }

  async function handleUpdate(event) {
    event.preventDefault()

    if (isUpdatingRef.current) {
      return
    }

    setSubmitted(true)
    setActionError('')
    setSuccessMessage('')

    if (!name.trim()) {
      nameInputRef.current?.focus()
      return
    }

    if (getEmailError(email)) {
      emailInputRef.current?.focus()
      return
    }

    if (!password || password.length < 10) {
      passwordInputRef.current?.focus()
      return
    }

    isUpdatingRef.current = true
    setIsUpdating(true)

    try {
      const updatedUser = await updateAdminUser(selectedUser.id, {
        name: name.trim(),
        email: email.trim(),
        password,
      })

      setSelectedUser(updatedUser)
      setUsers((currentUsers) =>
        currentUsers.map((user) =>
          user.id === updatedUser.id ? updatedUser : user,
        ),
      )
      setPassword('')
      setIsEditing(false)
      setSuccessMessage('User updated successfully.')
    } catch (error) {
      setActionError(getRequestErrorMessage(error, 'Unable to update this user.'))
    } finally {
      isUpdatingRef.current = false
      setIsUpdating(false)
    }
  }

  async function handleDelete(user) {
    if (isDeletingRef.current) {
      return
    }

    const confirmed = window.confirm(
      `Delete ${user.name || 'this user'}? This action cannot be undone.`,
    )

    if (!confirmed) {
      return
    }

    isDeletingRef.current = true
    setIsDeleting(true)
    setActionError('')
    setSuccessMessage('')

    try {
      await deleteAdminUser(user.id)
      setUsers((currentUsers) =>
        currentUsers.filter((currentUser) => currentUser.id !== user.id),
      )

      if (selectedUser?.id === user.id) {
        setSelectedUser(null)
        setIsEditing(false)
      }

      setSuccessMessage('User deleted successfully.')
    } catch (error) {
      setActionError(getRequestErrorMessage(error, 'Unable to delete this user.'))
    } finally {
      isDeletingRef.current = false
      setIsDeleting(false)
    }
  }

  return (
    <main className="login-page">
      <section className="admin-content" aria-labelledby="users-heading">
        <header className="login-header">
          <h1 id="users-heading">User Management</h1>
          <p>View, update, or delete user accounts.</p>
        </header>

        <nav aria-label="Admin navigation" className="page-navigation">
          <Link to="/admin">Admin Dashboard</Link>
          <Link to="/home">Your profile</Link>
        </nav>

        {actionError && <p className="field-error" role="alert">{actionError}</p>}
        {successMessage && <p role="status">{successMessage}</p>}

        <section className="admin-section" aria-labelledby="user-list-heading">
          <h2 id="user-list-heading">Users</h2>

          {isLoadingUsers && <p role="status">Loading users...</p>}

          {!isLoadingUsers && usersError && (
            <div aria-live="polite">
              <p className="field-error" role="alert">{usersError}</p>
              <button
                className="secondary-button"
                onClick={() => setUsersRetryCount((count) => count + 1)}
                type="button"
              >
                Try again
              </button>
            </div>
          )}

          {!isLoadingUsers && !usersError && users.length === 0 && (
            <p>No users found.</p>
          )}

          {!isLoadingUsers && !usersError && users.length > 0 && (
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
                        <div className="admin-actions">
                          <button
                            className="secondary-button"
                            disabled={isDeleting || isLoadingDetails}
                            onClick={() => handleViewUser(user.id)}
                            type="button"
                          >
                            View
                          </button>
                          <button
                            className="danger-button"
                            disabled={isDeleting}
                            onClick={() => handleDelete(user)}
                            type="button"
                          >
                            {isDeleting ? 'Deleting...' : 'Delete'}
                          </button>
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </section>

        {isLoadingDetails && <p role="status">Loading user details...</p>}
        {detailsError && <p className="field-error" role="alert">{detailsError}</p>}

        {selectedUser && !isLoadingDetails && (
          <section className="admin-section" aria-labelledby="user-details-heading">
            <h2 id="user-details-heading">User details</h2>

            {!isEditing ? (
              <>
                <dl className="profile-details">
                  <div>
                    <dt>ID</dt>
                    <dd>{selectedUser.id}</dd>
                  </div>
                  <div>
                    <dt>Name</dt>
                    <dd>{selectedUser.name}</dd>
                  </div>
                  <div>
                    <dt>Email</dt>
                    <dd>{selectedUser.email}</dd>
                  </div>
                </dl>
                <button className="submit-button" onClick={handleEdit} type="button">
                  Edit user
                </button>
              </>
            ) : (
              <form className="login-form" onSubmit={handleUpdate} noValidate>
                <div className="field-group">
                  <label htmlFor="edit-name">Name</label>
                  <input
                    ref={nameInputRef}
                    aria-describedby={nameError ? 'edit-name-error' : undefined}
                    aria-invalid={Boolean(nameError)}
                    autoComplete="name"
                    id="edit-name"
                    name="name"
                    onBlur={() => setNameTouched(true)}
                    onChange={(event) => setName(event.target.value)}
                    required
                    type="text"
                    value={name}
                  />
                  {nameError && (
                    <p className="field-error" id="edit-name-error">
                      {nameError}
                    </p>
                  )}
                </div>

                <div className="field-group">
                  <label htmlFor="edit-email">Email address</label>
                  <input
                    ref={emailInputRef}
                    aria-describedby={emailError ? 'edit-email-error' : undefined}
                    aria-invalid={Boolean(emailError)}
                    autoComplete="email"
                    id="edit-email"
                    name="email"
                    onBlur={() => setEmailTouched(true)}
                    onChange={(event) => setEmail(event.target.value)}
                    required
                    type="email"
                    value={email}
                  />
                  {emailError && (
                    <p className="field-error" id="edit-email-error">
                      {emailError}
                    </p>
                  )}
                </div>

                <PasswordField
                  autoComplete="new-password"
                  error={passwordError}
                  id="edit-password"
                  inputRef={passwordInputRef}
                  label="New password (required)"
                  onBlur={() => setPasswordTouched(true)}
                  onChange={(event) => setPassword(event.target.value)}
                  value={password}
                />
                <p className="form-help">
                  Enter a new password with at least 10 characters to save changes.
                </p>

                <div className="form-actions">
                  <button className="submit-button" disabled={isUpdating} type="submit">
                    {isUpdating ? 'Saving...' : 'Save changes'}
                  </button>
                  <button
                    className="secondary-button"
                    disabled={isUpdating}
                    onClick={handleCancelEdit}
                    type="button"
                  >
                    Cancel
                  </button>
                </div>
              </form>
            )}
          </section>
        )}
      </section>
    </main>
  )
}

export default AdminUsersPage
