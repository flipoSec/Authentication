import { useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import { forgotPassword } from '../services/authService.js'

const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/

function getEmailError(email) {
  const trimmedEmail = email.trim()

  if (!trimmedEmail) {
    return 'Enter your email address.'
  }

  if (!EMAIL_PATTERN.test(trimmedEmail)) {
    return 'Enter a valid email address.'
  }

  return ''
}

function ForgotPasswordPage() {
  const [email, setEmail] = useState('')
  const [emailTouched, setEmailTouched] = useState(false)
  const [submitted, setSubmitted] = useState(false)
  const [isLoading, setIsLoading] = useState(false)
  const [apiError, setApiError] = useState('')
  const [successMessage, setSuccessMessage] = useState('')
  const emailInputRef = useRef(null)
  const isSubmittingRef = useRef(false)

  const emailError = (submitted || emailTouched) && getEmailError(email)

  async function handleSubmit(event) {
    event.preventDefault()

    if (isSubmittingRef.current) {
      return
    }

    setSubmitted(true)
    setApiError('')
    setSuccessMessage('')

    if (getEmailError(email)) {
      emailInputRef.current?.focus()
      return
    }

    isSubmittingRef.current = true
    setIsLoading(true)

    try {
      const response = await forgotPassword(email.trim())
      setSuccessMessage(
        (typeof response === 'string' ? response : response?.message) ||
          'If an account exists for this email, a reset link has been sent.',
      )
    } catch (error) {
      if (error.response) {
        setApiError(
          error.response.data?.message ||
            'Unable to send reset link. Please try again.',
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
      <section className="login-content" aria-labelledby="forgot-password-heading">
        <header className="login-header">
          <h1 id="forgot-password-heading">Forgot password?</h1>
          <p>Enter your email address and we'll send you a link to reset your password.</p>
        </header>

        <form className="login-form" onSubmit={handleSubmit} noValidate>
          <div className="field-group">
            <label htmlFor="email">Email address</label>
            <input
              ref={emailInputRef}
              autoComplete="email"
              aria-describedby={emailError ? 'email-error' : undefined}
              aria-invalid={Boolean(emailError)}
              id="email"
              name="email"
              onBlur={() => setEmailTouched(true)}
              onChange={(event) => {
                setEmail(event.target.value)
                setApiError('')
                setSuccessMessage('')
              }}
              placeholder="you@example.com"
              required
              type="email"
              value={email}
            />
            {emailError && (
              <p className="field-error" id="email-error">
                {emailError}
              </p>
            )}
          </div>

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
            {isLoading ? 'Sending...' : 'Send reset link'}
          </button>
        </form>

        <p className="registration-prompt">
          <Link to="/login">Back to sign in</Link>
        </p>
      </section>
    </main>
  )
}

export default ForgotPasswordPage