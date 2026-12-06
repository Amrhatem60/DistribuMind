import { NavLink, Outlet, useNavigate } from 'react-router-dom'
import { useState } from 'react'
import { LayoutDashboard, Package, Truck, ShoppingCart, Boxes, Users, Wallet, ChartNoAxesCombined, Settings, ChevronDown, Search, Bell, Menu, X, LogOut, Building2, ClipboardList, RotateCcw, BrainCircuit, ShieldCheck } from 'lucide-react'
import { logout } from '../services/auth'

const groups = [
 {label:'Overview', items:[['/','Dashboard',LayoutDashboard]]},
 {label:'Master data', items:[['/products','Products',Package],['/categories','Categories',ClipboardList],['/suppliers','Suppliers',Building2],['/customers','Customers',Users],['/warehouses','Warehouses',Boxes]]},
 {label:'Operations', items:[['/purchase-orders','Purchase orders',ShoppingCart],['/goods-receipts','Goods receipts',ClipboardList],['/inventory','Inventory',Boxes],['/price-lists','Price lists',ClipboardList],['/sales-orders','Sales orders',ShoppingCart],['/fulfilment','Fulfilment',Truck]]},
 {label:'Finance & delivery', items:[['/invoices','Invoices',Wallet],['/payments','Payments',Wallet],['/deliveries','Delivery plans',Truck],['/vehicles','Vehicles',Truck],['/returns','Returns',RotateCcw]]},
 {label:'Intelligence', items:[['/demand-planning','Demand planning',ChartNoAxesCombined],['/profitability','Profitability',ChartNoAxesCombined],['/what-if','What-if scenarios',BrainCircuit]]},
 {label:'Administration', items:[['/users','Users',Users],['/roles','Roles',ShieldCheck],['/audit-log','Audit log',Settings]]}
]
export function Shell() {
 const [open,setOpen]=useState(false), [query,setQuery]=useState('')
 const navigate=useNavigate()
 const close=()=>setOpen(false)
 const filtered=groups.map(g=>({...g,items:g.items.filter(i=>i[1].toLowerCase().includes(query.toLowerCase()))})).filter(g=>g.items.length)
 return <div className="app-shell">
  {open && <button className="mobile-scrim" onClick={close} aria-label="Close menu"/>}
  <aside className={`sidebar ${open?'sidebar-open':''}`}>
   <div className="brand"><div className="brand-mark">D</div><div><b>DistribuMind</b><span>WHOLESALE ERP</span></div><button className="mobile-close" onClick={close}><X size={18}/></button></div>
   <div className="workspace"><div className="workspace-icon"><Building2 size={17}/></div><div><b>Logic Forge Trading</b><small>Workspace</small></div><ChevronDown size={15}/></div>
   <div className="nav-search"><Search size={15}/><input placeholder="Search menu..." value={query} onChange={e=>setQuery(e.target.value)}/></div>
   <nav>{filtered.map(group=><div className="nav-group" key={group.label}><p>{group.label}</p>{group.items.map(([to,label,Icon])=><NavLink end={to==='/'} onClick={close} key={to} to={to} className={({isActive})=>`nav-link ${isActive?'active':''}`}><Icon size={17}/><span>{label}</span></NavLink>)}</div>)}</nav>
   <div className="sidebar-bottom"><div className="help-card"><div className="help-icon">?</div><div><b>Need a hand?</b><small>Visit help center</small></div></div><div className="profile"><div className="avatar">RY</div><div className="profile-text"><b>Rahma Yasser</b><small>Administrator</small></div><button title="Log out" onClick={()=>{logout();navigate('/login')}}><LogOut size={17}/></button></div></div>
  </aside>
  <main className="main-area">
   <header className="topbar"><button className="mobile-menu" onClick={()=>setOpen(true)}><Menu/></button><div className="crumb">Workspace <span>/</span> <b>Management</b></div><div className="top-actions"><div className="status-pill"><i/> System operational</div><button className="icon-button" aria-label="Notifications"><Bell size={18}/><i/></button><div className="top-avatar">RY</div></div></header>
   <div className="page-content"><Outlet/></div>
   <footer className="footer">© 2026 DistribuMind <span>Wholesale & Distribution ERP</span></footer>
  </main>
 </div>
}