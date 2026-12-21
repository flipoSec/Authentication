import { useRef, useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import PasswordField from '../components/PasswordField.jsx'
import { resetPassword } from '../services/authService.js'

function getPasswordError(password) {
  if (!password) {
    return 'Enter your new password.'
  }

  if (password.length < 10) {
    return 'Password must contain at least 10 characters.'
  }

  return ''
}

function ResetPasswordPage() {
  const [searchParams] = useSearchParams()
  const token = searchParams.get('token')?.trim() || ''

  const [newPassword, setNewPassword] = useState('')
  const [confirmPassword, setConfirmPassword] = useState('')
  const [newPasswordTouched, setNewPasswordTouched] = useState(false)
  const [confirmPasswordTouched, setConfirmPasswordTouched] = useState(false)
  const [submitted, setSubmitted] = useState(false)
  const [isLoading, setIsLoading] = useState(false)
  const [apiError, setApiError] = useState('')
  const [successMessage, setSuccessMessage] = useState('')

  const newPasswordInputRef = useRef(null)
  const confirmPasswordInputRef = useRef(null)
  const isSubmittingRef = useRef(false)

  const newPasswordError =
    (submitted || newPasswordTouched) && getPasswordError(newPassword)

  const confirmPasswordError =
    (submitted || confirmPasswordTouched) &&
    (!confirmPassword
      ? 'Confirm your password.'
      : newPassword !== confirmPassword
        ? 'Passwords do not match.'
        : '')

  async function handleSubmit(event) {
    event.preventDefault()

    if (isSubmittingRef.current || !token) {
      return
    }

    setSubmitted(true)
    setApiError('')
    setSuccessMessage('')

    if (getPasswordError(newPassword)) {
      newPasswordInputRef.current?.focus()
      return
    }

    if (!confirmPassword || newPassword !== confirmPassword) {
      confirmPasswordInputRef.current?.focus()
      return
    }

    isSubmittingRef.current = true
    setIsLoading(true)

    try {
      const response = await resetPassword(token, newPassword, confirmPassword)
      setNewPassword('')
      setConfirmPassword('')
      setNewPasswordTouched(false)
      setConfirmPasswordTouched(false)
      setSubmitted(false)
      setSuccessMessage(
        (typeof response === 'string' ? response : response?.message) ||
          'Your password has been reset successfully.',
      )
    } catch (error) {
      if (error.response) {
        setApiError(
          error.response.data?.message ||
            'Unable to reset your password. Please try again.',
        )
      } else {
        setApiError('Unable to connect to the server. Please try again.')
      }
    } finally {
      isSubmittingRef.current = false
      setIsLoading(false)
    }
  }

  return (
    <main className="login-page">
      <section className="login-content" aria-labelledby="reset-password-heading">
        <header className="login-header">
          <h1 id="reset-password-heading">Reset password</h1>
          <p>Enter your new password below.</p>
        </header>

        {!token ? (
          <>
            <p className="field-error" role="alert">
              This reset link is invalid or incomplete. Request a new link to continue.
            </p>
            <p className="registration-prompt">
              <Link to="/forgot-password">Request a new reset link</Link>
            </p>
          </>
        ) : (
          <>
            <form className="login-form" onSubmit={handleSubmit} noValidate>
              <PasswordField
                autoComplete="new-password"
                error={newPasswordError}
                id="newPassword"
                inputRef={newPasswordInputRef}
                label="New password"
                onBlur={() => setNewPasswordTouched(true)}
                onChange={(event) => {
                  setNewPassword(event.target.value)
                  setApiError('')
                  setSuccessMessage('')
                }}
                value={newPassword}
              />

              <PasswordField
                autoComplete="new-password"
                error={confirmPasswordError}
                id="confirmPassword"
                inputRef={confirmPasswordInputRef}
                label="Confirm password"
                onBlur={() => setConfirmPasswordTouched(true)}
                onChange={(event) => {
                  setConfirmPassword(event.target.value)
                  setApiError('')
                  setSuccessMessage('')
                }}
                value={confirmPassword}
              />

              {apiError && (
                <p className="field-error" role="alert">
                  {apiError}
                </p>
              )}

              {successMessage && (
                <p role="status">
                  {successMessage}
                </p>
              )}

              <button
                className="submit-button"
                disabled={isLoading}
                type="submit"
              >
                {isLoading ? 'Resetting password...' : 'Reset password'}
              </button>
            </form>

            {successMessage && (
              <p className="registration-prompt">
                <Link to="/login">Back to sign in</Link>
              </p>
            )}
          </>
        )}

        {!successMessage && token && (
          <p className="registration-prompt">
            <Link to="/login">Back to sign in</Link>
          </p>
        )}
      </section>
    </main>
  )
}

export default ResetPasswordPage
