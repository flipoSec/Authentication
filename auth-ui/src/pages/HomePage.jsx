import { useState } from 'react'
import { useAuth } from '../auth/AuthContext.js'

function HomePage() {
  const { logout } = useAuth()
  const [isLoggingOut, setIsLoggingOut] = useState(false)

  async function handleLogout() {
    setIsLoggingOut(true)
    await logout()
  }

  return (
    <main className="login-page">
      <section className="login-content" aria-labelledby="home-heading">
        <header className="login-header">
          <h1 id="home-heading">You are authenticated</h1>
          <p>This temporary page confirms your session is active.</p>
        </header>

        <button
          className="submit-button"
          disabled={isLoggingOut}
          onClick={handleLogout}
          type="button"
        >
          {isLoggingOut ? 'Signing out...' : 'Log out'}
        </button>
      </section>
    </main>
  )
}

export default HomePage
