import { useMemo, useState } from 'react'
import { Plus, Search, Download, SlidersHorizontal, MoreHorizontal, X, Check } from 'lucide-react'
import { mockData } from '../../data/mockData'
import { addRecord } from '../../data/store'

const descriptions={
 products:'Manage your product catalogue, units, categories and selling information.',
 categories:'Organize products into clear categories.',
 suppliers:'Keep supplier information and purchasing relationships organized.',
 customers:'Manage business customers, contacts and credit information.',
 warehouses:'Track warehouse locations and operational details.',
 'purchase-orders':'Create and monitor purchase orders sent to suppliers.',
 'goods-receipts':'Record received goods and reconcile them with purchase orders.',
 inventory:'Monitor stock balances and movements across warehouses.',
 'price-lists':'Maintain wholesale pricing for your customers.',
 'sales-orders':'Create customer orders and monitor order progress.',
 fulfilment:'Review order picking, packing and fulfilment status.',
 invoices:'Track issued invoices, due dates and outstanding balances.',
 payments:'Record incoming payments and allocate them to invoices.',
 deliveries:'Coordinate delivery plans, stops and delivery status.',
 vehicles:'Manage vehicles assigned to distribution operations.',
 returns:'Review return requests, inspections and dispositions.',
 'demand-planning':'Review demand signals and suggested replenishment.',
 profitability:'Understand revenue, cost and gross margin performance.',
 'what-if':'Compare business scenarios using configurable assumptions.',
 users:'Manage application users and their account status.',
 roles:'Review role definitions and access levels.',
 'audit-log':'Review important actions recorded across the system.'
}
const fields={
 products:['Product name','SKU','Category','Unit','Price','Stock'],
 suppliers:['Supplier name','Contact','Email','Phone','Status'],
 customers:['Customer name','Contact','Email','Credit limit','Balance','Status'],
 warehouses:['Warehouse name','Location','Manager','Capacity','Status'],
 'purchase-orders':['PO number','Supplier','Order date','Total','Status'],
 'goods-receipts':['Receipt ID','Purchase order','Warehouse','Received date','Status'],
 inventory:['Product','SKU','Warehouse','On hand','Reserved','Available'],
 'sales-orders':['Order number','Customer','Order date','Total','Status'],
 invoices:['Invoice number','Customer','Issue date','Due date','Amount','Status'],
 payments:['Payment ID','Customer','Date','Method','Amount','Status'],
 'price-lists':['Price list','Customer group','Currency','Products','Status'],
 fulfilment:['Order number','Warehouse','Items','Assigned to','Status'],
 deliveries:['Plan ID','Delivery date','Vehicle','Stops','Status'],
 vehicles:['Vehicle','Plate number','Driver','Capacity','Status'],
 returns:['Return ID','Customer','Order','Request date','Status'],
 users:['Name','Email','Role','Last active','Status'],
 roles:['Role','Description','Users','Access level'],
 'audit-log':['Date & time','User','Action','Module','Record'],
 'demand-planning':['Product','Warehouse','Forecast demand','Suggested reorder','Confidence'],
 profitability:['Product / Customer','Revenue','Cost','Gross profit','Margin'],
 'what-if':['Scenario','Created by','Last updated','Status']
}
const statusClass=s=>/active|paid|received|delivered|completed|approved|confirmed|healthy/i.test(s)?'success':/pending|processing|draft|review|awaiting|partial|in progress/i.test(s)?'warning':/overdue|blocked|cancelled|low/i.test(s)?'danger':'neutral'
export function ModulePage({moduleKey,title}){
 const [search,setSearch]=useState(''),[modal,setModal]=useState(false),[rows,setRows]=useState(()=>mockData[moduleKey]||[])
 const cols=fields[moduleKey]||['Name','Reference','Details','Status']
 const filtered=useMemo(()=>rows.filter(row=>Object.values(row).join(' ').toLowerCase().includes(search.toLowerCase())),[rows,search])
 function save(e){e.preventDefault();const fd=new FormData(e.currentTarget);const obj={};cols.forEach((c,i)=>obj[c]=fd.get(`f${i}`)||'—');setRows(old=>[obj,...old]);addRecord(moduleKey,obj);setModal(false)}
 return <div className="page-enter"><div className="page-heading"><div><div className="eyebrow">WORKSPACE / {title.toUpperCase()}</div><h1>{title}</h1><p>{descriptions[moduleKey]}</p></div><div className="heading-actions"><button className="secondary-button"><Download size={16}/> Export</button><button className="primary-button" onClick={()=>setModal(true)}><Plus size={17}/> Add {title.replace(/s$/,'').replace('ies','y')}</button></div></div>
 <div className="module-summary"><div><span className="summary-dot blue-dot"/><div><small>Total records</small><b>{rows.length.toLocaleString()}</b></div></div><div><span className="summary-dot green-dot"/><div><small>Showing</small><b>{filtered.length}</b></div></div><div><span className="summary-dot purple-dot"/><div><small>Last updated</small><b>Today</b></div></div></div>
 <section className="panel module-panel"><div className="table-toolbar"><div className="search-box"><Search size={17}/><input placeholder={`Search ${title.toLowerCase()}...`} value={search} onChange={e=>setSearch(e.target.value)}/></div><div className="toolbar-actions"><button className="secondary-button small-button"><SlidersHorizontal size={15}/> Filter</button><button className="secondary-button small-button"><MoreHorizontal size={16}/></button></div></div>
 <div className="table-scroll"><table className="data-table"><thead><tr>{cols.map(c=><th key={c}>{c.toUpperCase()}</th>)}<th></th></tr></thead><tbody>{filtered.length?filtered.map((row,i)=><tr key={i}>{cols.map(c=>{const value=row[c]??row[c.toLowerCase()]??'—';return <td key={c}>{/status/i.test(c)?<span className={`badge ${statusClass(String(value))}`}>{value}</span>:c.toLowerCase().includes('amount')||c.toLowerCase()==='total'||c.toLowerCase()==='price'||c.toLowerCase()==='balance'||c.toLowerCase().includes('revenue')||c.toLowerCase().includes('profit')? <b>{value}</b>:value}</td>})}<td><button className="row-more" aria-label="More actions"><MoreHorizontal size={17}/></button></td></tr>):<tr><td colSpan={cols.length+1} className="empty-cell">No records found. Try another search or add a new record.</td></tr>}</tbody></table></div>
 <div className="table-footer"><span>Showing <b>{filtered.length}</b> of <b>{rows.length}</b> records</span><div><button disabled>Previous</button><button className="current-page">1</button><button disabled>Next</button></div></div></section>
 {modal&&<div className="modal-backdrop" onClick={()=>setModal(false)}><form className="modal" onClick={e=>e.stopPropagation()} onSubmit={save}><div className="modal-head"><div><h2>Add {title.replace(/s$/,'')}</h2><p>Enter the information below to create a record.</p></div><button type="button" className="icon-button" onClick={()=>setModal(false)}><X/></button></div><div className="modal-fields">{cols.slice(0,6).map((c,i)=><label key={c}>{c}<input name={`f${i}`} required placeholder={`Enter ${c.toLowerCase()}`}/></label>)}</div><div className="modal-actions"><button type="button" className="secondary-button" onClick={()=>setModal(false)}>Cancel</button><button className="primary-button"><Check size={16}/> Save record</button></div></form></div>}
 </div>
}