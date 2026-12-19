import { useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { ArrowDown, ArrowRight, BarChart3, Boxes, BrainCircuit, Building2, Eye, EyeOff, LayoutDashboard, Package, ShoppingCart, Truck, Wallet } from 'lucide-react'
import { login } from '../../services/auth'
import { useI18n,LanguageSwitcher } from '../../i18n/LocaleProvider'

const features = [
  ['Purchasing & suppliers', 'Follow purchase orders from approval through goods receipt.', ShoppingCart],
  ['Inventory & warehouses', 'See stock availability, reorder levels and warehouse transfers.', Boxes],
  ['Sales & customers', 'Manage pricing, customer credit and order fulfilment.', Building2],
  ['Finance & invoicing', 'Issue invoices, allocate payments and track receivables.', Wallet],
  ['Delivery & distribution', 'Assign vehicles and follow each delivery stop.', Truck],
  ['Analytics & What-If', 'Explore operating metrics and compare scenarios with AI explanations.', BrainCircuit],
]

function Brand() {
  return <Link className="public-brand" to="/welcome"><span className="brand-mark"><Boxes size={20}/></span>DistribuMind</Link>
}

function ProductPreview() {
  const {t}=useI18n('auth')
  return <div className="product-preview" aria-label={t("Illustrative workspace preview")}>
    <div className="preview-sidebar"><Boxes size={21}/><LayoutDashboard size={17}/><Package size={17}/><Truck size={17}/></div>
    <div className="preview-workspace">
      <header><strong>{t("Operations overview")}</strong><span>{t("Illustrative preview")}</span></header>
      <div className="preview-metrics"><div><BarChart3 size={16}/>{t("Invoiced sales")}</div><div><Package size={16}/>{t("Stock availability")}</div><div><Truck size={16}/>{t("Delivery progress")}</div></div>
      <div className="preview-chart" aria-hidden="true">
        <strong>{t("Revenue activity")}</strong>
        <svg viewBox="0 0 420 145" role="presentation" preserveAspectRatio="none"><path d="M0 120H420 M0 88H420 M0 56H420 M0 24H420" stroke="#e6eef9" fill="none"/><path d="M0 113 C34 108 39 90 75 92 S120 114 152 91 S188 60 226 67 S279 81 308 54 S368 58 420 16V145H0Z" fill="#e9f1ff"/><path d="M0 113 C34 108 39 90 75 92 S120 114 152 91 S188 60 226 67 S279 81 308 54 S368 58 420 16" fill="none" stroke="#2962df" strokeWidth="3"/></svg>
      </div>
      <div className="preview-footer"><span><ShoppingCart size={16}/> {t("Purchase orders")}</span><span><BrainCircuit size={16}/> {t("Scenario analysis")}</span></div>
    </div>
  </div>
}

export function Welcome() {
  const {t}=useI18n('auth')
  return <main className="public-page">
    <header className="public-nav"><Brand/><nav aria-label={t("Public navigation")}><a href="#capabilities">{t("Capabilities")}</a><Link to="/login">{t("Sign in")}</Link><Link className="primary-button" to="/register">{t("Create account")}</Link><LanguageSwitcher/></nav></header>
    <section className="public-hero">
      <div className="hero-copy"><span className="public-kicker"><span/> {t("Wholesale & distribution ERP")}</span><h1>{t("Intelligent distribution.")}<br/><em>{t("Smarter decisions.")}</em></h1>
        <p>{t("Manage purchasing, inventory, sales, finance, and distribution in one connected, AI-powered ERP workspace.")}</p>
        <div className="public-actions"><Link to="/register" className="primary-button">{t("Create account")} <ArrowRight size={17}/></Link><Link to="/login" className="secondary-button">{t("Sign in")}</Link></div>
        <a className="hero-anchor" href="#capabilities"><ArrowDown size={15}/> {t("Explore the workspace")}</a>
      </div><ProductPreview/>
    </section>
    <section className="public-features" id="capabilities"><header><h2>{t("From purchase order to delivery")}</h2><p>{t("Track each part of wholesale distribution in the same workspace.")}</p></header>
      <div className="feature-grid">{features.map(([title, description, Icon]) => <article key={title}><span><Icon size={20}/></span><h3>{t(title)}</h3><p>{t(description)}</p></article>)}</div>
    </section>
    <footer className="public-nav public-footer"><Brand/><span>{t("Wholesale & distribution ERP")}</span><Link to="/login">{t("Sign in")} <ArrowRight size={15}/></Link></footer>
  </main>
}

export function AccountForm() {
  const {t,error:localError}=useI18n('auth')
  const [show, setShow] = useState(false)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const navigate = useNavigate()
  async function submit(event) {
    event.preventDefault()
    const fields = new FormData(event.currentTarget)
    setBusy(true)
    setError('')
    try {
      await login(fields.get('email').trim(), fields.get('password'))
      navigate('/', { replace: true })
    } catch (cause) { setError(cause.message) }
    finally { setBusy(false) }
  }
  return <main className="account-page">
    <aside className="account-aside"><Brand/><div><span className="public-kicker">{t("DistribuMind workspace")}</span><h2>{t("Keep your operations connected.")}</h2><p>{t("From the first purchase order to the final delivery.")}</p><ProductPreview/></div><Link to="/welcome">{t("Back to welcome")}</Link></aside>
    <section className="account-panel"><div className="locale-auth-toolbar"><LanguageSwitcher/></div><Brand/><form className="account-form" onSubmit={submit}>
      <header><h1>{t("Welcome back")}</h1><p>{t("Sign in to your DistribuMind workspace.")}</p></header>
      <label>{t("Email address")}<input name="email" type="email" dir="ltr" autoComplete="username" maxLength={180} required/></label>
      <label htmlFor="account-password">{t("Password")}</label>
      <div className="account-password">
        <input id="account-password" dir="ltr" name="password" type={show?'text':'password'} autoComplete="current-password" required/>
        <button type="button" aria-label={t(show?'Hide password':'Show password')} onClick={()=>setShow(value=>!value)}>
          {show?<EyeOff size={18}/>:<Eye size={18}/>}
        </button>
      </div>
      {error && <p className="workspace-error" role="alert">{localError(error)}</p>}
      <button className="primary-button" disabled={busy}>{t(busy?'Signing in…':'Sign in')} <ArrowRight size={17}/></button>
      <p className="account-links">{t("New to DistribuMind?")} <Link to="/register">{t("Request an account")}</Link></p>
      <Link className="account-back" to="/welcome">{t("Back to welcome")}</Link>
    </form></section>
  </main>
}
