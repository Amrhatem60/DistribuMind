import { useEffect, useRef, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { ArrowRight, KeyRound, ShieldCheck } from 'lucide-react'
import { finishMockRegistration, mockOtpMode, requestMockOtp, signInWithOtp, verifyMockRegistration } from '../../services/auth'
import { homeForRoles } from '../../app/Shell'
import { AccountForm } from './PublicPages'
import './passwordless.css'
import { useI18n,LanguageSwitcher } from '../../i18n/LocaleProvider'

export function AuthEntry({ registering = false }) {
  const {t}=useI18n('auth')
  const [mode, setMode] = useState(null)
  useEffect(() => {
    const controller = new AbortController()
    mockOtpMode(controller.signal).then(setMode).catch(() => {
      if (!controller.signal.aborted) setMode('error')
    })
    return () => controller.abort()
  }, [])
  if (mode === null) return <main className="phase-e-auth-state" role="status"><LanguageSwitcher/>{t("Checking sign-in options\u2026")}</main>
  if (mode === 'error') return <main className="phase-e-auth-state" role="alert"><LanguageSwitcher/>
    {t("Sign-in is temporarily unavailable.")} <button className="secondary-button" onClick={() => location.reload()}>{t("Retry")}</button>
  </main>
  if (mode) return <PasswordlessForm registering={registering} />
  return registering ? <main className="phase-e-auth-state"><LanguageSwitcher/>
    <h1>{t("Request an account")}</h1><p>{t("Contact your administrator to arrange access.")}</p><Link to="/login">{t("Back to sign in")}</Link>
  </main> : <AccountForm />
}

function PasswordlessForm({ registering }) {
  const {t,error:localError,number}=useI18n('auth')
  const navigate = useNavigate()
  const [identifier, setIdentifier] = useState('')
  const [challenge, setChallenge] = useState(null)
  const [code, setCode] = useState('')
  const [ticket, setTicket] = useState(null)
  const [name, setName] = useState('')
  const [complete, setComplete] = useState(false)
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const [seconds, setSeconds] = useState(0)
  const input = useRef(null)
  const purpose = registering ? 'REGISTER' : 'LOGIN'

  useEffect(() => {
    if (!challenge || ticket) return
    const update = () => setSeconds(Math.max(0, Math.ceil((challenge.resendAt - Date.now()) / 1000)))
    update()
    const timer = setInterval(update, 500)
    return () => clearInterval(timer)
  }, [challenge, ticket])
  useEffect(() => { input.current?.focus() }, [challenge, ticket])

  async function issue() {
    const delivered = await requestMockOtp(identifier, purpose)
    setCode('')
    setSeconds(delivered.resendAfter)
    setChallenge({ ...delivered, resendAt: Date.now() + delivered.resendAfter * 1000 })
  }

  async function task(operation) {
    setError('')
    setBusy(true)
    try { await operation() }
    catch (cause) { setError(cause.message || 'Try again.') }
    finally { setBusy(false) }
  }

  function submit(event) {
    event.preventDefault()
    task(async () => {
      if (ticket) {
        await finishMockRegistration(ticket, name.trim())
        setComplete(true)
      } else if (!challenge) {
        await issue()
      } else if (registering) {
        const verified = await verifyMockRegistration(challenge.challengeId, code)
        setTicket(verified.ticket)
      } else {
        const user = await signInWithOtp(challenge.challengeId, code)
        navigate(homeForRoles(user.roles), { replace: true })
      }
    })
  }

  return <main className="phase-e-auth">
    <aside className="phase-e-auth-aside">
      <Link to="/welcome" className="phase-e-brand"><span className="brand-mark">D</span>DistribuMind</Link>
      <div><ShieldCheck size={30} aria-hidden="true" /><h2>{t("Wholesale & distribution ERP")}</h2>
        <p>{t("Sign in to manage the work your role authorizes.")}</p></div>
    </aside>
    <section className="phase-e-auth-content">
      <div className="phase-e-auth-card"><LanguageSwitcher/>
        <div className="phase-e-auth-note"><KeyRound size={17} aria-hidden="true" /><div><strong>{t("Development only \u00b7 Mock OTP")}</strong>
          <p>{t("Codes appear on this screen. This does not verify ownership of an email address or phone number.")}</p></div></div>
        <h1>{t(complete ? 'Registration submitted' : registering ? 'Request workspace access' : 'Sign in to DistribuMind')}</h1>
        {complete ? <><p role="status">{t("If the identifier is eligible, an administrator can assign a role and activate the account.")}</p>
          <Link to="/login">{t("Back to sign in")}</Link></> :
          <form onSubmit={submit}>
            <fieldset disabled={busy}>
              {!challenge && <label>{t("Email or phone number")}
                <input ref={input} name="identifier" dir="ltr" autoComplete="username" required maxLength={180}
                  placeholder={t("name@example.com or +20…")} value={identifier} onChange={event => setIdentifier(event.target.value)} />
              </label>}
              {challenge && !ticket && <>
                <p>{t('Enter the four-digit code for {identifier}.',{identifier:'\u2066'+identifier+'\u2069'})}</p>
                <p className="phase-e-mock-code">{t("Mock code")} <strong>{challenge.mockCode}</strong></p>
                <label className="phase-e-code-label">{t("Four-digit code")}
                  <span className="phase-e-code-entry">
                    <input ref={input} name="code" dir="ltr" type="text" inputMode="numeric" autoComplete="one-time-code"
                      aria-label={t("Four-digit code")} required pattern="[0-9]{4}" maxLength={4} value={code}
                      onChange={event => setCode(event.target.value.replace(/[\u0660-\u0669\u06f0-\u06f9]/g,digit=>String(digit.charCodeAt(0)%16)).replace(/[^0-9]/g, '').slice(0, 4))} />
                    <span className="phase-e-code-boxes" aria-hidden="true">{[0, 1, 2, 3].map(index =>
                      <span key={index} className={index === code.length ? 'current' : ''}>{code[index]}</span>)}</span>
                  </span>
                </label>
                <div className="phase-e-code-actions">
                  <button type="button" className="secondary-button" disabled={seconds > 0} onClick={() => task(issue)}>
                    {seconds ? t('Resend in {seconds}s',{seconds:number(seconds)}) : t('Resend code')}
                  </button>
                  <button type="button" className="secondary-button" onClick={() => { setChallenge(null); setError('') }}>{t("Change identifier")}</button>
                </div>
              </>}
              {ticket && <label>{t("Full name")}<input ref={input} name="fullName" autoComplete="name" required maxLength={150}
                value={name} onChange={event => setName(event.target.value)} /></label>}
              {error && <p className="module-error" role="alert">{localError(error)}</p>}
              <button type="submit" className="primary-button">
                {t(busy ? 'Please wait…' : ticket ? 'Submit registration' : challenge ? 'Verify code'
                  : registering ? 'Get verification code' : 'Get sign-in code')}
                <ArrowRight size={16} aria-hidden="true" />
              </button>
            </fieldset>
          </form>}
        {!complete && (registering ? <Link to="/login">{t("Already have an account? Sign in")}</Link>
          : <Link to="/register">{t("Request an account")}</Link>)}
      </div>
    </section>
  </main>
}
