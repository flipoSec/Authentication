import { useState } from 'react'

function PasswordField({
  error,
  autoComplete = 'current-password',
  id = 'password',
  inputRef,
  label = 'Password',
  onBlur,
  onChange,
  value,
}) {
  const [isVisible, setIsVisible] = useState(false)
  const errorId = `${id}-error`

  return (
    <div className="field-group">
      <label htmlFor={id}>{label}</label>
      <div className="password-input">
        <input
          ref={inputRef}
          autoComplete={autoComplete}
          aria-describedby={error ? errorId : undefined}
          aria-invalid={Boolean(error)}
          id={id}
          name={id}
          onBlur={onBlur}
          onChange={onChange}
          placeholder="Enter your password"
          required
          type={isVisible ? 'text' : 'password'}
          value={value}
        />
        <button
          aria-controls={id}
          aria-label={isVisible ? 'Hide password' : 'Show password'}
          aria-pressed={isVisible}
          className="password-toggle"
          onClick={() => setIsVisible((visible) => !visible)}
          type="button"
        >
          {isVisible ? (
            <svg aria-hidden="true" viewBox="0 0 20 20">
              <path d="m3 3 14 14M8.6 8.6a2 2 0 0 0 2.8 2.8" />
              <path d="M6.2 5.3A9.8 9.8 0 0 1 10 4.5c4.3 0 7.4 4.3 7.4 5.5a9.9 9.9 0 0 1-2.1 2.8M4.1 7.1C2.9 8.1 2.4 9.4 2.4 10c0 1.2 3.2 5.5 7.6 5.5a9 9 0 0 0 2.1-.3" />
            </svg>
          ) : (
            <svg aria-hidden="true" viewBox="0 0 20 20">
              <path d="M2.4 10S5.6 4.5 10 4.5s7.6 4.3 7.6 5.5-3.2 5.5-7.6 5.5S2.4 11.2 2.4 10Z" />
              <circle cx="10" cy="10" r="2" />
            </svg>
          )}
        </button>
      </div>
      {error && (
        <p className="field-error" id={errorId}>
          {error}
        </p>
      )}
    </div>
  )
}

export default PasswordField
