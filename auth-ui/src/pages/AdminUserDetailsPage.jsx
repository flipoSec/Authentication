import { useEffect, useRef, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import PasswordField from '../components/PasswordField.jsx'
import {
  deleteAdminUser,
  getAdminUser,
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
  if (error?.response?.status === 400) {
    return 'The user ID is invalid.'
  }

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

function AdminUserDetailsPage() {
  const { id } = useParams()
  const navigate = useNavigate()
  const [user, setUser] = useState(null)
  const [isLoading, setIsLoading] = useState(true)
  const [errorMessage, setErrorMessage] = useState('')
  const [retryCount, setRetryCount] = useState(0)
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

    async function loadUser() {
      setUser(null)
      setErrorMessage('')
      setIsLoading(true)

      if (!id?.trim()) {
        setErrorMessage('The user ID is invalid.')
        setIsLoading(false)
        return
      }

      try {
        const response = await getAdminUser(id)

        if (!response || typeof response !== 'object' || Array.isArray(response)) {
          throw Object.assign(new Error('Invalid user response.'), {
            invalidResponse: true,
          })
        }

        if (isActive) {
          setUser(response)
        }
      } catch (error) {
        if (isActive) {
          setErrorMessage(
            error?.invalidResponse
              ? 'The server returned invalid user details.'
              : getRequestErrorMessage(error, 'Unable to load this user.'),
          )
        }
      } finally {
        if (isActive) {
          setIsLoading(false)
        }
      }
    }

    loadUser()

    return () => {
      isActive = false
    }
  }, [id, retryCount])

  function handleEdit() {
    setName(user.name || '')
    setEmail(user.email || '')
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
      const updatedUser = await updateAdminUser(user.id, {
        name: name.trim(),
        email: email.trim(),
        password,
      })

      setUser(updatedUser)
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

  async function handleDelete() {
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
      navigate('/admin/users', { replace: true })
    } catch (error) {
      setActionError(getRequestErrorMessage(error, 'Unable to delete this user.'))
    } finally {
      isDeletingRef.current = false
      setIsDeleting(false)
    }
  }

  return (
    <main className="login-page">
      <section className="admin-content" aria-labelledby="user-details-heading">
        <header className="login-header">
          <h1 id="user-details-heading">User Details</h1>
        </header>

        <nav aria-label="Admin navigation" className="page-navigation">
          <Link to="/admin/users">Back to users</Link>
          <Link to="/admin">Admin Dashboard</Link>
          <Link to="/home">Your profile</Link>
        </nav>

        {isLoading && <p role="status">Loading user details...</p>}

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

        {user && !isLoading && (
          <>
            {actionError && <p className="field-error" role="alert">{actionError}</p>}
            {successMessage && <p role="status">{successMessage}</p>}

            <section className="admin-section" aria-label="Selected user">
              {!isEditing ? (
                <>
                  <dl className="profile-details">
                    <div>
                      <dt>ID</dt>
                      <dd>{user.id}</dd>
                    </div>
                    <div>
                      <dt>Name</dt>
                      <dd>{user.name}</dd>
                    </div>
                    <div>
                      <dt>Email</dt>
                      <dd>{user.email}</dd>
                    </div>
                  </dl>
                  <div className="admin-actions">
                    <button
                      className="submit-button"
                      disabled={isDeleting}
                      onClick={handleEdit}
                      type="button"
                    >
                      Edit user
                    </button>
                    <button
                      className="danger-button"
                      disabled={isDeleting}
                      onClick={handleDelete}
                      type="button"
                    >
                      {isDeleting ? 'Deleting...' : 'Delete user'}
                    </button>
                  </div>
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
          </>
        )}
      </section>
    </main>
  )
}

export default AdminUserDetailsPage
