import { useRef, useState } from 'react'
import PasswordField from '../components/PasswordField.jsx'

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

function LoginPage() {
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [emailTouched, setEmailTouched] = useState(false)
  const [passwordTouched, setPasswordTouched] = useState(false)
  const [submitted, setSubmitted] = useState(false)
  const emailInputRef = useRef(null)
  const passwordInputRef = useRef(null)

  const emailError = (submitted || emailTouched) && getEmailError(email)
  const passwordError = (submitted || passwordTouched) && !password && 'Enter your password.'

  function handleSubmit(event) {
    event.preventDefault()
    setSubmitted(true)

    if (getEmailError(email)) {
      emailInputRef.current?.focus()
      return
    }

    if (!password) {
      passwordInputRef.current?.focus()
    }
  }

  return (
    <main className="login-page">
      <section className="login-content" aria-labelledby="login-heading">
        <header className="login-header">
          <h1 id="login-heading">Sign in</h1>
          <p>Enter your email and password to access your account.</p>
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
            error={passwordError}
            inputRef={passwordInputRef}
            onBlur={() => setPasswordTouched(true)}
            onChange={(event) => setPassword(event.target.value)}
            value={password}
          />

          <div className="form-options">
            <label className="remember-option" htmlFor="remember">
              <input id="remember" name="remember" type="checkbox" />
              <span>Remember me</span>
            </label>
            <a href="#forgot-password">Forgot password?</a>
          </div>

          <button className="submit-button" type="submit">
            Sign in
          </button>
        </form>

        <p className="registration-prompt">
          Don’t have an account? <a href="#register">Create account</a>
        </p>
      </section>
    </main>
  )
}

export default LoginPage
