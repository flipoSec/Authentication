import { useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import PasswordField from '../components/PasswordField.jsx'
import { register } from '../services/authService.js'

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

function getPasswordError(password) {
  if (!password) {
    return 'Enter your password.'
  }

  if (password.length < 10) {
    return 'Password must contain at least 10 characters.'
  }

  return ''
}

function RegistrationPage() {
  const [name, setName] = useState('')
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [confirmPassword, setConfirmPassword] = useState('')

  const [nameTouched, setNameTouched] = useState(false)
  const [emailTouched, setEmailTouched] = useState(false)
  const [passwordTouched, setPasswordTouched] = useState(false)
  const [confirmPasswordTouched, setConfirmPasswordTouched] = useState(false)
  const [submitted, setSubmitted] = useState(false)

  const nameInputRef = useRef(null)
  const emailInputRef = useRef(null)
  const passwordInputRef = useRef(null)
  const confirmPasswordInputRef = useRef(null)

  const [loading, setLoading] = useState(false)
  const [apiError, setApiError] = useState('')
  const [successMessage, setSuccessMessage] = useState('')

  const nameError =
    (submitted || nameTouched) && !name.trim() && 'Enter your name.'

  const emailError =
    (submitted || emailTouched) && getEmailError(email)

  const passwordError =
    (submitted || passwordTouched) && getPasswordError(password)

  const confirmPasswordError =
    (submitted || confirmPasswordTouched) &&
    !confirmPassword &&
    'Confirm your password.'

  const passwordsDoNotMatch =
    (submitted || confirmPasswordTouched) &&
    password &&
    confirmPassword &&
    password !== confirmPassword

  async function handleSubmit(event) {
    event.preventDefault()
    setSubmitted(true)
    setApiError('')
    setSuccessMessage('')

    if (!name.trim()) {
      nameInputRef.current?.focus()
      return
    }

    if (getEmailError(email)) {
      emailInputRef.current?.focus()
      return
    }

    if (getPasswordError(password)) {
      passwordInputRef.current?.focus()
      return
    }

    if (!confirmPassword || password !== confirmPassword) {
      confirmPasswordInputRef.current?.focus()
      return
    }

    try {
      setLoading(true)

      await register(name.trim(), email.trim(), password)

      setName('')
      setEmail('')
      setPassword('')
      setConfirmPassword('')
      setNameTouched(false)
      setEmailTouched(false)
      setPasswordTouched(false)
      setConfirmPasswordTouched(false)
      setSubmitted(false)
      setSuccessMessage(
        'Account created successfully. Please check your email to verify your account.',
      )
    } catch (error) {
      if (error.response) {
        setApiError(
          error.response.data.message || 'Registration failed. Please try again.',
        )
      } else {
        setApiError('Unable to connect to the server. Please try again.')
      }
    } finally {
      setLoading(false)
    }
  }

  return (
    <main className="login-page">
      <section className="login-content" aria-labelledby="registration-heading">
        <header className="login-header">
          <h1 id="registration-heading">Create account</h1>
          <p>Enter your details to create a new account.</p>
        </header>

        <form className="login-form" onSubmit={handleSubmit} noValidate>
          <div className="field-group">
            <label htmlFor="name">Full name</label>
            <input
              ref={nameInputRef}
              autoComplete="name"
              aria-describedby={nameError ? 'name-error' : undefined}
              aria-invalid={Boolean(nameError)}
              id="name"
              name="name"
              onBlur={() => setNameTouched(true)}
              onChange={(event) => setName(event.target.value)}
              placeholder="Enter your full name"
              required
              type="text"
              value={name}
            />
            {nameError && (
              <p className="field-error" id="name-error">
                {nameError}
              </p>
            )}
          </div>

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
              onChange={(event) => setEmail(event.target.value)}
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

          <PasswordField
            autoComplete="new-password"
            error={passwordError}
            inputRef={passwordInputRef}
            onBlur={() => setPasswordTouched(true)}
            onChange={(event) => setPassword(event.target.value)}
            value={password}
          />

          <PasswordField
            autoComplete="new-password"
            error={confirmPasswordError || (passwordsDoNotMatch && 'Passwords do not match.')}
            id="confirmPassword"
            inputRef={confirmPasswordInputRef}
            label="Confirm password"
            onBlur={() => setConfirmPasswordTouched(true)}
            onChange={(event) => setConfirmPassword(event.target.value)}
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
            disabled={loading}
            type="submit"
          >
            {loading ? 'Creating account...' : 'Create account'}
          </button>
        </form>

        <p className="registration-prompt">
          Already have an account? <Link to="/login">Sign in</Link>
        </p>
      </section>
    </main>
  )
}

export default RegistrationPage
