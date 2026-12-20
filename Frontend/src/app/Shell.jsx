import { Link, NavLink, Outlet, useLocation, useNavigate } from 'react-router-dom'
import { useEffect, useRef, useState } from 'react'
import { LayoutDashboard, Package, Truck, ShoppingCart, Boxes, Users, Wallet, ChartNoAxesCombined, Settings, Search, Bell, Menu, X, LogOut, Building2, ClipboardList, RotateCcw, BrainCircuit, ShieldCheck, Calculator } from 'lucide-react'
import { getCurrentUser, logout, updateCurrentUser } from '../services/auth'
import { apiRequest } from '../services/api'
import { useI18n, LanguageSwitcher } from '../i18n/LocaleProvider'

const groups = [
 {label:'Overview', items:[['/dashboard','Dashboard',LayoutDashboard],['/assistant','DistribuMIND Ai Assistant',BrainCircuit]]},
 {label:'Master data', items:[['/products','Products',Package],['/categories','Categories',ClipboardList],['/suppliers','Suppliers',Building2],['/customers','Customers',Users],['/warehouses','Warehouses',Boxes]]},
 {label:'Operations', items:[['/purchase-orders','Purchase orders',ShoppingCart],['/goods-receipts','Goods receipts',ClipboardList],['/inventory','Inventory',Boxes],['/inventory/stock-health','Stock health',Boxes],['/price-lists','Price lists',ClipboardList],['/sales-orders','Sales orders',ShoppingCart],['/fulfilment','Fulfilment',Truck]]},
 {label:'Finance & delivery', items:[['/invoices','Invoices',Wallet],['/payments','Payments',Wallet],['/deliveries','Delivery plans',Truck],['/vehicles','Vehicles',Truck],['/returns','Returns',RotateCcw]]},
 {label:'Intelligence', items:[['/analytics/intelligence','Business intelligence',ChartNoAxesCombined],['/demand-planning','Demand planning',ChartNoAxesCombined],['/profitability','Profitability',ChartNoAxesCombined],['/what-if','What-if scenarios',BrainCircuit]]},
 {label:'Decision support', items:[['/decision-center','Decision & Optimization Center',Calculator]]},
 {label:'Administration', items:[['/users','Users',Users],['/roles','Roles',ShieldCheck],['/notification-management','Notification management',Bell],['/audit-log','Audit log',Settings]]}
]

const menuRoles = {
 '/': ['ADMIN','MANAGER','SUPER_ADMIN'], '/assistant': ['ADMIN','MANAGER','SUPER_ADMIN','WAREHOUSE','PURCHASING','FINANCE'],
 '/dashboard': ['ADMIN','MANAGER','SUPER_ADMIN','FINANCE','PURCHASING','SALES_REP','WAREHOUSE'],
 '/suppliers': ['ADMIN','MANAGER','PURCHASING','WAREHOUSE','FINANCE','SUPER_ADMIN'],
 '/customers': ['ADMIN','MANAGER','SALES_REP','FINANCE','PURCHASING','SUPER_ADMIN'],
 '/purchase-orders': ['ADMIN','MANAGER','PURCHASING','WAREHOUSE','FINANCE','SUPER_ADMIN'],
 '/goods-receipts': ['MANAGER','PURCHASING','WAREHOUSE','SUPER_ADMIN'],
 '/inventory': ['ADMIN','MANAGER','PURCHASING','WAREHOUSE','SALES_REP','FINANCE','SUPER_ADMIN'],
 '/inventory/stock-health': ['ADMIN','MANAGER','PURCHASING','WAREHOUSE','FINANCE','SUPER_ADMIN'],
 '/price-lists': ['MANAGER','PURCHASING','SALES_REP','FINANCE','SUPER_ADMIN'],
 '/sales-orders': ['MANAGER','SALES_REP','WAREHOUSE','FINANCE','DELIVERY_COORDINATOR','SUPER_ADMIN'],
 '/fulfilment': ['MANAGER','SALES_REP','WAREHOUSE','FINANCE','DELIVERY_COORDINATOR','SUPER_ADMIN'],
 '/invoices': ['MANAGER','FINANCE','SALES_REP','SUPER_ADMIN'],
 '/payments': ['MANAGER','FINANCE','SUPER_ADMIN'],
 '/deliveries': ['MANAGER','DELIVERY','DELIVERY_COORDINATOR','WAREHOUSE','FINANCE','SUPER_ADMIN'],
 '/vehicles': ['MANAGER','DELIVERY_COORDINATOR','SUPER_ADMIN'],
 '/returns': ['MANAGER','FINANCE','WAREHOUSE','SALES_REP','SUPER_ADMIN'],
 '/demand-planning': ['MANAGER','PURCHASING','SUPER_ADMIN','WAREHOUSE'],
 '/profitability': ['MANAGER','FINANCE','SUPER_ADMIN'],
 '/analytics/intelligence': ['MANAGER','FINANCE','SUPER_ADMIN'],
 '/what-if': ['MANAGER','SUPER_ADMIN'],
 '/decision-center': ['MANAGER','ADMIN','SUPER_ADMIN','PURCHASING','WAREHOUSE','FINANCE'],
 '/operations-research': ['MANAGER','ADMIN','SUPER_ADMIN'],
 '/users': ['ADMIN','SUPER_ADMIN'],
 '/roles': ['ADMIN','SUPER_ADMIN'],
 '/notification-management': ['ADMIN','SUPER_ADMIN'],
 '/audit-log': ['ADMIN','MANAGER','SUPER_ADMIN'],
}

export function homeForRoles(roles = []) {
 const home = [['/', menuRoles['/']], ['/invoices', ['FINANCE']], ['/inventory', ['WAREHOUSE']],
  ['/purchase-orders', ['PURCHASING']], ['/deliveries', ['DELIVERY','DELIVERY_COORDINATOR']], ['/customers', ['SALES_REP']]]
 return home.find(([,allowed])=>roles.some(role=>allowed.includes(role)))?.[0] || '/products'
}

export function canOpen(path, roles = []) {
 return !menuRoles[path] || roles.some(role => menuRoles[path].includes(role))
}

export function Shell() {
 const {t,role,date,error}=useI18n('shell')
 const [open,setOpen]=useState(false), [query,setQuery]=useState('')
 const [notificationsOpen,setNotificationsOpen]=useState(false),[notifications,setNotifications]=useState([]),[notificationError,setNotificationError]=useState('')
 const [unreadCount,setUnreadCount]=useState(0)
 const [notificationsLoading,setNotificationsLoading]=useState(false)
 const menuButton=useRef(null), closeButton=useRef(null), bellButton=useRef(null)
 useEffect(()=>{
  if(!open)return
  const frame=requestAnimationFrame(()=>closeButton.current?.focus())
  return()=>cancelAnimationFrame(frame)
 },[open])
 useEffect(()=>{
  function escape(event){
   if(event.key!=='Escape')return
   if(open){setOpen(false);menuButton.current?.focus()}
   if(notificationsOpen){setNotificationsOpen(false);bellButton.current?.focus()}
  }
  document.addEventListener('keydown',escape)
  return()=>document.removeEventListener('keydown',escape)
 },[open,notificationsOpen])
 useEffect(()=>{
  const controller=new AbortController()
  const update=()=>apiRequest('/notifications/unread-count',{signal:controller.signal}).then(value=>{
   if(!controller.signal.aborted)setUnreadCount(value)
  }).catch(()=>{})
  update()
  const timer=setInterval(update,60000)
  window.addEventListener('distribumind:notifications-updated',update)
  return()=>{controller.abort();clearInterval(timer);window.removeEventListener('distribumind:notifications-updated',update)}
 },[])
 const navigate=useNavigate()
 const location=useLocation()
 const [collapsed,setCollapsed]=useState(false)
 const heading=groups.flatMap(group=>group.items).find(([path])=>path===(location.pathname==='/'?'/dashboard':location.pathname))?.[1]||'Management'
 const [user,setUser]=useState(getCurrentUser())
 useEffect(()=>{let active=true;apiRequest('/auth/me').then(value=>{if(active){updateCurrentUser(value);setUser(value)}}).catch(()=>{});return()=>{active=false}},[])
 const close=()=>setOpen(false)
 const filtered=groups.map(group=>({...group,items:group.items.filter(([path,label])=>{
  return canOpen(path,user?.roles)&&[label,t(label)].some(value=>value.toLowerCase().includes(query.trim().toLowerCase()))
 })})).filter(group=>group.items.length)
 const initials=(user?.fullName||'User').split(/\s+/).map(part=>part[0]).slice(0,2).join('').toUpperCase()
 const roles=(user?.roles||[]).map(role).join(', ')
 async function signOut(){await logout();navigate('/login',{replace:true})}
 async function toggleNotifications(){
  if(notificationsOpen){setNotificationsOpen(false);return}
  setNotificationsOpen(true);setNotificationError('');setNotificationsLoading(true)
  try{const page=await apiRequest('/notifications?unreadOnly=true&page=0&size=10');setNotifications(page?.content||[])}
  catch(cause){setNotificationError(cause instanceof Error?cause.message:'Unable to load notifications.')}
  finally{setNotificationsLoading(false)}
 }
 async function markNotificationRead(id){
  try{await apiRequest(`/notifications/${id}/read`,{method:'PATCH'});setNotifications(items=>items.filter(item=>item.id!==id));window.dispatchEvent(new Event('distribumind:notifications-updated'))}
  catch(cause){setNotificationError(cause instanceof Error?cause.message:'Unable to update notification.')}
 }
 async function markAllNotificationsRead(){
  try{await apiRequest('/notifications/read-all',{method:'PATCH'});setNotifications([]);window.dispatchEvent(new Event('distribumind:notifications-updated'))}
  catch(cause){setNotificationError(cause instanceof Error?cause.message:'Unable to update notifications.')}
 }
 return <div className={collapsed?'app-shell sidebar-collapsed':'app-shell'}>
  <a href="#workspace-content" className="skip-link">{t('Skip to content')}</a>
  {open && <button className="mobile-scrim" onClick={()=>{close();menuButton.current?.focus()}} aria-label={t('Close menu')}/>}
  <aside id="workspace-navigation" className={`sidebar ${open?'sidebar-open':''}`}>
   <div className="brand"><div className="brand-mark">D</div><div><b>DistribuMind</b><span>{t('WHOLESALE ERP')}</span></div><button ref={closeButton} className="mobile-close" onClick={()=>{close();menuButton.current?.focus()}} aria-label={t('Close menu')}><X size={18}/></button></div>
   <div className="workspace"><div className="workspace-icon"><Building2 size={17}/></div><div><b>DistribuMind</b><small>{t('Workspace')}</small></div></div>
   <div className="nav-search"><Search size={15}/><input aria-label={t('Search menu')} placeholder={t('Search menu...')} value={query} onChange={e=>setQuery(e.target.value)}/></div>
   <nav aria-label={t('Navigation')}>{!filtered.length&&<p className="nav-empty" role="status">{t('No matching destinations')}</p>}{filtered.map(group=><div className="nav-group" key={group.label}><p>{t(group.label)}</p>{group.items.map(([to,label,Icon])=><NavLink end={to==='/dashboard'} onClick={close} key={to} to={to} title={t(label)} aria-label={t(label)} className={({isActive})=>`nav-link ${isActive||to==='/dashboard'&&location.pathname==='/'?'active':''}`}><Icon size={17} aria-hidden="true"/><span>{t(label)}</span></NavLink>)}</div>)}</nav>
   <div className="sidebar-bottom"><div className="profile"><div className="avatar">{initials}</div><div className="profile-text"><b><bdi>{user?.fullName||t('Account')}</bdi></b><small>{roles||t('User')}</small></div><button title={t('Log out')} aria-label={t('Log out')} onClick={signOut}><LogOut size={17}/></button></div></div>
  </aside>
  <main className="main-area">
   <header className="topbar">
    <button ref={menuButton} className="mobile-menu" onClick={()=>setOpen(true)} aria-label={t('Open menu')} aria-controls="workspace-navigation" aria-expanded={open}><Menu/></button>
    <button type="button" className="secondary-button sidebar-collapse" aria-pressed={collapsed} aria-controls="workspace-navigation" aria-label={t(collapsed?'Expand sidebar':'Collapse sidebar')} onClick={()=>{setCollapsed(value=>!value);setQuery('')}}><Menu size={15}/></button>
    <div className="crumb">{t('Workspace')} <span>/</span> <b>{t(heading)}</b></div>
    <div className="top-actions">
     <LanguageSwitcher/><div className="status-pill"><i/> {t('Signed in')}</div>
     <button ref={bellButton} className="icon-button" aria-label={t('Notifications ({count} unread)',{count:unreadCount})} aria-expanded={notificationsOpen} onClick={toggleNotifications}><Bell size={18}/>{unreadCount>0&&<span className="phase-e-bell-count" aria-hidden="true">{unreadCount>99?'99+':unreadCount}</span>}</button>
     {notificationsOpen&&<section className="notifications-menu" aria-label={t('Unread notifications')}>
      <div className="notifications-heading"><Link to="/notifications" onClick={()=>setNotificationsOpen(false)}>{t('Open center')}</Link><button onClick={markAllNotificationsRead} disabled={!unreadCount}>{t('Mark all read')}</button></div>
      {notificationError&&<p className="notifications-error" role="alert">{error(notificationError)}</p>}
      {notificationsLoading?<p className="notifications-empty" role="status">{t('Loading…')}</p>:notifications.length?notifications.map(item=><button className="notification-item" key={item.id} onClick={()=>markNotificationRead(item.id)}><b dir="auto">{item.title||item.type}</b><span dir="auto">{item.message}</span><small>{date(item.createdAt,{dateStyle:'medium',timeStyle:'short'})}</small></button>):!notificationError&&<p className="notifications-empty">{t('No unread notifications.')}</p>}
     </section>}
     <details className="account-menu" onKeyDown={event=>{
      if(event.key==='Escape'&&event.currentTarget.open){
       event.currentTarget.open=false
       event.currentTarget.querySelector('summary').focus()
      }
     }}>
      <summary className="top-avatar" aria-label={t('Your account')}>{initials}</summary>
      <div className="account-menu-panel">
       <b><bdi>{user?.fullName||t('Account')}</bdi></b>
       {user?.email&&<small dir="ltr">{user.email}</small>}
       <small>{roles||t('User')}</small>
       <button className="secondary-button" onClick={signOut}><LogOut size={16}/> {t('Log out')}</button>
      </div>
     </details>
    </div>
   </header>
   <div className="page-content" id="workspace-content" tabIndex={-1}>{location.state?.accountCreated&&<p className="procurement-success" role="status">{t('Your account is ready.')}</p>}
    {location.pathname==='/'||canOpen(location.pathname,user?.roles) ? <Outlet context={user}/> : <p role="alert">{t('Your assigned roles do not grant access to this workspace.')}</p>}</div>
   {location.pathname!=='/assistant'&&user?.roles?.some(role=>menuRoles['/assistant'].includes(role))&&<Link to="/assistant" className="assistant-launcher" aria-label={t('Open DistribuMIND Ai Assistant')}><BrainCircuit size={23}/></Link>}
   <footer className="footer">{t("© 2026 DistribuMind")+" "}<span>{t('Wholesale & Distribution ERP')}</span></footer>
  </main>
 </div>
}


