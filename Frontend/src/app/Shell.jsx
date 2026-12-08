import { Link, NavLink, Outlet, useLocation, useNavigate } from 'react-router-dom'
import { useEffect, useState } from 'react'
import { LayoutDashboard, Package, Truck, ShoppingCart, Boxes, Users, Wallet, ChartNoAxesCombined, Settings, ChevronDown, Search, Bell, Menu, X, LogOut, Building2, ClipboardList, RotateCcw, BrainCircuit, ShieldCheck } from 'lucide-react'
import { getCurrentUser, logout, updateCurrentUser } from '../services/auth'
import { apiRequest } from '../services/api'

const groups = [
 {label:'Overview', items:[['/','Dashboard',LayoutDashboard],['/assistant','DistribuMIND Ai Assistant',BrainCircuit]]},
 {label:'Master data', items:[['/products','Products',Package],['/categories','Categories',ClipboardList],['/suppliers','Suppliers',Building2],['/customers','Customers',Users],['/warehouses','Warehouses',Boxes]]},
 {label:'Operations', items:[['/purchase-orders','Purchase orders',ShoppingCart],['/goods-receipts','Goods receipts',ClipboardList],['/inventory','Inventory',Boxes],['/price-lists','Price lists',ClipboardList],['/sales-orders','Sales orders',ShoppingCart],['/fulfilment','Fulfilment',Truck]]},
 {label:'Finance & delivery', items:[['/invoices','Invoices',Wallet],['/payments','Payments',Wallet],['/deliveries','Delivery plans',Truck],['/vehicles','Vehicles',Truck],['/returns','Returns',RotateCcw]]},
 {label:'Intelligence', items:[['/demand-planning','Demand planning',ChartNoAxesCombined],['/profitability','Profitability',ChartNoAxesCombined],['/what-if','What-if scenarios',BrainCircuit]]},
 {label:'Administration', items:[['/users','Users',Users],['/roles','Roles',ShieldCheck],['/audit-log','Audit log',Settings]]}
]

const menuRoles = {
 '/': ['ADMIN','MANAGER'], '/assistant': ['ADMIN','MANAGER'],
 '/suppliers': ['ADMIN','MANAGER','PURCHASING','WAREHOUSE','FINANCE'],
 '/customers': ['ADMIN','MANAGER','SALES_REP','FINANCE','PURCHASING'],
 '/purchase-orders': ['ADMIN','MANAGER','PURCHASING','WAREHOUSE','FINANCE'],
 '/goods-receipts': ['MANAGER','PURCHASING','WAREHOUSE'],
 '/inventory': ['ADMIN','MANAGER','PURCHASING','WAREHOUSE','SALES_REP','FINANCE'],
 '/price-lists': ['MANAGER','PURCHASING','SALES_REP','FINANCE'],
 '/sales-orders': ['MANAGER','SALES_REP','WAREHOUSE','FINANCE','DELIVERY_COORDINATOR'],
 '/fulfilment': ['MANAGER','SALES_REP','WAREHOUSE','FINANCE','DELIVERY_COORDINATOR'],
 '/invoices': ['MANAGER','FINANCE','SALES_REP'],
 '/payments': ['MANAGER','FINANCE'],
 '/deliveries': ['MANAGER','DELIVERY','DELIVERY_COORDINATOR','WAREHOUSE','FINANCE'],
 '/vehicles': ['MANAGER','DELIVERY_COORDINATOR'],
 '/returns': ['MANAGER','FINANCE','WAREHOUSE','SALES_REP'],
 '/demand-planning': ['MANAGER','PURCHASING'],
 '/profitability': ['MANAGER','FINANCE'],
 '/what-if': ['MANAGER'],
 '/users': ['ADMIN'],
 '/roles': ['ADMIN'],
 '/audit-log': ['ADMIN','MANAGER'],
}

export function homeForRoles(roles = []) {
 const home = [['/', ['ADMIN','MANAGER']], ['/invoices', ['FINANCE']], ['/inventory', ['WAREHOUSE']],
  ['/purchase-orders', ['PURCHASING']], ['/deliveries', ['DELIVERY','DELIVERY_COORDINATOR']], ['/customers', ['SALES_REP']]]
 return home.find(([,allowed])=>roles.some(role=>allowed.includes(role)))?.[0] || '/products'
}

export function Shell() {
 const [open,setOpen]=useState(false), [query,setQuery]=useState('')
 const [notificationsOpen,setNotificationsOpen]=useState(false),[notifications,setNotifications]=useState([]),[notificationError,setNotificationError]=useState('')
 const navigate=useNavigate()
 const location=useLocation()
 const [collapsed,setCollapsed]=useState(false)
 const heading=groups.flatMap(group=>group.items).find(([path])=>path===location.pathname)?.[1]||'Management'
 const [user,setUser]=useState(getCurrentUser())
 useEffect(()=>{let active=true;apiRequest('/auth/me').then(value=>{if(active){updateCurrentUser(value);setUser(value)}}).catch(()=>{});return()=>{active=false}},[])
 const close=()=>setOpen(false)
 const filtered=groups.map(group=>({...group,items:group.items.filter(([path,label])=>{
  const allowed=menuRoles[path]
  return (!allowed||user?.roles?.some(role=>allowed.includes(role)))&&label.toLowerCase().includes(query.trim().toLowerCase())
 })})).filter(group=>group.items.length)
 const initials=(user?.fullName||'User').split(/\s+/).map(part=>part[0]).slice(0,2).join('').toUpperCase()
 const roles=(user?.roles||[]).map(role=>role.replaceAll('_',' ').toLowerCase().replace(/\b\w/g,c=>c.toUpperCase())).join(', ')
 async function signOut(){await logout();navigate('/login',{replace:true})}
 async function toggleNotifications(){
  if(notificationsOpen){setNotificationsOpen(false);return}
  setNotificationsOpen(true);setNotificationError('')
  try{const page=await apiRequest('/notifications?unreadOnly=true&page=0&size=10');setNotifications(page?.content||[])}
  catch(cause){setNotificationError(cause instanceof Error?cause.message:'Unable to load notifications.')}
 }
 async function markNotificationRead(id){
  try{await apiRequest(`/notifications/${id}/read`,{method:'PATCH'});setNotifications(items=>items.filter(item=>item.id!==id))}
  catch(cause){setNotificationError(cause instanceof Error?cause.message:'Unable to update notification.')}
 }
 async function markAllNotificationsRead(){
  try{await apiRequest('/notifications/read-all',{method:'PATCH'});setNotifications([])}
  catch(cause){setNotificationError(cause instanceof Error?cause.message:'Unable to update notifications.')}
 }
 return <div className={collapsed?'app-shell sidebar-collapsed':'app-shell'}>
  {open && <button className="mobile-scrim" onClick={close} aria-label="Close menu"/>}
  <aside className={`sidebar ${open?'sidebar-open':''}`}>
   <div className="brand"><div className="brand-mark">D</div><div><b>DistribuMind</b><span>WHOLESALE ERP</span></div><button className="mobile-close" onClick={close} aria-label="Close menu"><X size={18}/></button></div>
   <div className="workspace"><div className="workspace-icon"><Building2 size={17}/></div><div><b>DistribuMind</b><small>Workspace</small></div><ChevronDown size={15}/></div>
   <div className="nav-search"><Search size={15}/><input aria-label="Search menu" placeholder="Search menu..." value={query} onChange={e=>setQuery(e.target.value)}/></div>
   <nav>{filtered.map(group=><div className="nav-group" key={group.label}><p>{group.label}</p>{group.items.map(([to,label,Icon])=><NavLink end={to==='/'} onClick={close} key={to} to={to} title={label} aria-label={label} className={({isActive})=>`nav-link ${isActive?'active':''}`}><Icon size={17}/><span>{label}</span></NavLink>)}</div>)}</nav>
   <div className="sidebar-bottom"><div className="profile"><div className="avatar">{initials}</div><div className="profile-text"><b>{user?.fullName||'Account'}</b><small>{roles||'User'}</small></div><button title="Log out" onClick={signOut}><LogOut size={17}/></button></div></div>
  </aside>
  <main className="main-area">
   <header className="topbar">
    <button className="mobile-menu" onClick={()=>setOpen(true)} aria-label="Open menu"><Menu/></button>
    <div className="crumb">Workspace <span>/</span> <b>{heading}</b></div>
    <button type="button" className="secondary-button sidebar-collapse" aria-pressed={collapsed} aria-label={collapsed?'Expand sidebar':'Collapse sidebar'} onClick={()=>setCollapsed(value=>!value)}><Menu size={15}/></button>
    <div className="top-actions">
     <div className="status-pill"><i/> Signed in</div>
     <button className="icon-button" aria-label="Notifications" aria-expanded={notificationsOpen} onClick={toggleNotifications}><Bell size={18}/>{notifications.length>0&&<i/>}</button>
     {notificationsOpen&&<section className="notifications-menu" aria-label="Unread notifications"><div className="notifications-heading"><b>Notifications</b><button onClick={markAllNotificationsRead} disabled={!notifications.length}>Mark all read</button></div>{notificationError&&<p className="notifications-error" role="alert">{notificationError}</p>}{notifications.length?notifications.map(item=><button className="notification-item" key={item.id} onClick={()=>markNotificationRead(item.id)}><b>{item.type}</b><span>{item.message}</span><small>{new Date(item.createdAt).toLocaleString()}</small></button>):<p className="notifications-empty">No unread notifications.</p>}</section>}
     <details className="account-menu" onKeyDown={event=>{
      if(event.key==='Escape'&&event.currentTarget.open){
       event.currentTarget.open=false
       event.currentTarget.querySelector('summary').focus()
      }
     }}>
      <summary className="top-avatar" aria-label="Your account">{initials}</summary>
      <div className="account-menu-panel">
       <b>{user?.fullName||'Account'}</b>
       {user?.email&&<small>{user.email}</small>}
       <small>{roles||'User'}</small>
       <button className="secondary-button" onClick={signOut}><LogOut size={16}/> Log out</button>
      </div>
     </details>
    </div>
   </header>
   <div className="page-content">{location.state?.accountCreated&&<p className="procurement-success" role="status">Your account is ready.</p>}<Outlet context={user}/></div>
   {location.pathname!=='/assistant'&&user?.roles?.some(role=>menuRoles['/assistant'].includes(role))&&<Link to="/assistant" className="assistant-launcher" aria-label="Open DistribuMIND Ai Assistant"><BrainCircuit size={23}/></Link>}
   <footer className="footer">© 2026 DistribuMind <span>Wholesale &amp; Distribution ERP</span></footer>
  </main>
 </div>
}


