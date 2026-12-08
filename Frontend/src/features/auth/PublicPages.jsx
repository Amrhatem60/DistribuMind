import { useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { ArrowDown, ArrowRight, BarChart3, Boxes, BrainCircuit, Building2, Eye, EyeOff, LayoutDashboard, Package, ShoppingCart, Truck, Wallet } from 'lucide-react'
import { login, register } from '../../services/auth'

const features = [
  ['Purchasing & suppliers', 'Follow purchase orders from approval through goods receipt.', ShoppingCart],
  ['Inventory & warehouses', 'See stock availability, reorder levels and warehouse transfers.', Boxes],
  ['Sales & customers', 'Manage pricing, customer credit and order fulfilment.', Building2],
  ['Finance & invoicing', 'Issue invoices, allocate payments and track receivables.', Wallet],
  ['Delivery & distribution', 'Assign vehicles and follow each delivery stop.', Truck],
  ['Analytics & What-If', 'Explore operating metrics and compare scenarios with AI explanations.', BrainCircuit],
]
const fieldNames = { fullName:'Full name', email:'Email address', phone:'Phone', password:'Password', confirmPassword:'Confirm password' }

function Brand() {
  return <Link className="public-brand" to="/welcome"><span className="brand-mark"><Boxes size={20}/></span>DistribuMind</Link>
}

function ProductPreview() {
  return <div className="product-preview" aria-label="Illustrative workspace preview">
    <div className="preview-sidebar"><Boxes size={21}/><LayoutDashboard size={17}/><Package size={17}/><Truck size={17}/></div>
    <div className="preview-workspace">
      <header><strong>Operations overview</strong><span>Illustrative preview</span></header>
      <div className="preview-metrics"><div><BarChart3 size={16}/>Invoiced sales</div><div><Package size={16}/>Stock availability</div><div><Truck size={16}/>Delivery progress</div></div>
      <div className="preview-chart" aria-hidden="true">
        <strong>Revenue activity</strong>
        <svg viewBox="0 0 420 145" role="presentation" preserveAspectRatio="none"><path d="M0 120H420 M0 88H420 M0 56H420 M0 24H420" stroke="#e6eef9" fill="none"/><path d="M0 113 C34 108 39 90 75 92 S120 114 152 91 S188 60 226 67 S279 81 308 54 S368 58 420 16V145H0Z" fill="#e9f1ff"/><path d="M0 113 C34 108 39 90 75 92 S120 114 152 91 S188 60 226 67 S279 81 308 54 S368 58 420 16" fill="none" stroke="#2962df" strokeWidth="3"/></svg>
      </div>
      <div className="preview-footer"><span><ShoppingCart size={16}/> Purchase orders</span><span><BrainCircuit size={16}/> Scenario analysis</span></div>
    </div>
  </div>
}

export function Welcome() {
  return <main className="public-page">
    <header className="public-nav"><Brand/><nav aria-label="Public navigation"><a href="#capabilities">Capabilities</a><Link to="/login">Sign in</Link><Link className="primary-button" to="/register">Create account</Link></nav></header>
    <section className="public-hero">
      <div className="hero-copy"><span className="public-kicker"><span/> Wholesale & distribution ERP</span><h1>Intelligent distribution.<br/><em>Smarter decisions.</em></h1>
        <p>Manage purchasing, inventory, sales, finance, and distribution in one connected, AI-powered ERP workspace.</p>
        <div className="public-actions"><Link to="/register" className="primary-button">Create account <ArrowRight size={17}/></Link><Link to="/login" className="secondary-button">Sign in</Link></div>
        <a className="hero-anchor" href="#capabilities"><ArrowDown size={15}/> Explore the workspace</a>
      </div><ProductPreview/>
    </section>
    <section className="public-features" id="capabilities"><header><h2>From purchase order to delivery</h2><p>Track each part of wholesale distribution in the same workspace.</p></header>
      <div className="feature-grid">{features.map(([title, description, Icon]) => <article key={title}><span><Icon size={20}/></span><h3>{title}</h3><p>{description}</p></article>)}</div>
    </section>
    <footer className="public-nav public-footer"><Brand/><span>Wholesale & distribution ERP</span><Link to="/login">Sign in <ArrowRight size={15}/></Link></footer>
  </main>
}

export function AccountForm({ creating = false }) {
  const [show, setShow] = useState(false)
  const [password, setPassword] = useState('')
  const [confirmation, setConfirmation] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [fieldErrors,setFieldErrors]=useState({})
  const navigate = useNavigate()
  async function submit(event) {
    event.preventDefault()
    const fields = new FormData(event.currentTarget)
    const email = fields.get('email').trim()
    if (creating && password !== confirmation) { setError('The passwords do not match.'); return }
    setBusy(true)
    setError('')
    setFieldErrors({})
    try {
      if (creating) await register({ fullName: fields.get('fullName').trim(), email, phone: fields.get('phone').trim() || null, password, confirmPassword: confirmation })
      else await login(email, password)
      navigate('/', { replace: true, state: creating ? { accountCreated: true } : null })
    } catch (cause) { setError(cause.message);setFieldErrors(cause.fields ?? {}) }
    finally { setBusy(false) }
  }
  const strength = password.length < 8 ? 'Use at least 8 characters.' : password.length >= 12 && /[^\p{L}\s]/u.test(password) ? 'Stronger password' : 'Minimum length met. A longer passphrase is stronger.'
  return <main className="account-page">
    <aside className="account-aside"><Brand/><div><span className="public-kicker">DistribuMind workspace</span><h2>Keep your operations connected.</h2><p>From the first purchase order to the final delivery.</p><ProductPreview/></div><Link to="/welcome">Back to welcome</Link></aside>
    <section className="account-panel"><Brand/><form className="account-form" onSubmit={submit}>
      <header><h1>{creating ? 'Create your account' : 'Welcome back'}</h1><p>{creating ? 'Enter your details to open a DistribuMind workspace session.' : 'Sign in to your DistribuMind workspace.'}</p></header>
      {creating && <label>Full name<input name="fullName" autoComplete="name" maxLength={150} required/></label>}
      <label>Email address<input name="email" type="email" autoComplete="username" maxLength={180} required/></label>
      {creating && <label>Phone <small>Optional</small><input name="phone" type="tel" autoComplete="tel" maxLength={40}/></label>}
      <label htmlFor="account-password">Password</label><div className="account-password"><input id="account-password" type={show ? 'text' : 'password'} autoComplete={creating ? 'new-password' : 'current-password'} minLength={creating ? 8 : undefined} maxLength={creating ? 100 : undefined} value={password} onChange={event => setPassword(event.target.value)} aria-describedby={creating ? 'password-feedback' : undefined} required/><button type="button" aria-label={show ? 'Hide password' : 'Show password'} onClick={() => setShow(value => !value)}>{show ? <EyeOff size={18}/> : <Eye size={18}/>}</button></div>
      {creating && <><small id="password-feedback" aria-live="polite">{strength}</small><label>Confirm password<input type={show ? 'text' : 'password'} autoComplete="new-password" maxLength={100} value={confirmation} onChange={event => setConfirmation(event.target.value)} aria-invalid={Boolean(confirmation && password !== confirmation)} required/></label></>}
      {error && <div className="workspace-error" role="alert"><span>{error}</span>
        {Object.keys(fieldErrors).length>0&&<ul>{Object.entries(fieldErrors).map(([field,message])=><li key={field}>{fieldNames[field]||field} · {message}</li>)}</ul>}
      </div>}
      <button className="primary-button" disabled={busy}>{busy ? (creating ? 'Creating account…' : 'Signing in…') : (creating ? 'Create account' : 'Sign in')} <ArrowRight size={17}/></button>
      <p className="account-links">{creating ? 'Already have an account?' : 'New to DistribuMind?'} <Link to={creating ? '/login' : '/register'}>{creating ? 'Sign in' : 'Create an account'}</Link></p>
      <Link className="account-back" to="/welcome">Back to welcome</Link>
    </form></section>
  </main>
}
