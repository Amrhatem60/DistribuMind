import {useEffect,useRef,useState} from 'react'
import {Link,useOutletContext} from 'react-router-dom'
import {apiRequest} from '../../services/api'
import {useI18n} from '../../i18n/LocaleProvider'
import {WorkflowBadge} from '../../components/WorkspacePrimitives'

const masterFields={
  categories:[['name','Category'],['description','Description']],
  suppliers:[['name','Supplier'],['contactPerson','Contact person'],['email','Email'],['phone','Phone'],['address','Address'],['taxNumber','Tax number']],
  customers:[['code','Code'],['name','Customer'],['contactName','Contact'],['email','Email'],['phone','Phone'],['address','Address'],['creditLimit','Credit limit'],['paymentTermsDays','Payment terms (days)']],
  warehouses:[['code','Code'],['name','Warehouse'],['address','Address'],['city','City'],['description','Description']],
  users:[['fullName','Full name'],['email','Email'],['phone','Phone'],['roles','Roles']],
  units:[['code','Code'],['name','Unit'],['allowsDecimal','Decimal quantities']],
}
const stockRoles=['ADMIN','MANAGER','PURCHASING','WAREHOUSE','FINANCE','SUPER_ADMIN']
const salesRoles=['MANAGER','SALES_REP','WAREHOUSE','FINANCE','DELIVERY_COORDINATOR','SUPER_ADMIN']
const invoiceRoles=['MANAGER','FINANCE','SALES_REP','SUPER_ADMIN']
const paymentRoles=['MANAGER','FINANCE','SUPER_ADMIN']

function RecentTable({title,rows,columns,t}) {
  return <section className="business-record-section"><h3>{t(title)}</h3>
    {!rows.length?<p>{t('No matching records in the recent authorized selection.')}</p>:<div className="table-scroll" tabIndex={0} role="region" aria-label={t(title)}><table className="data-table">
      <thead><tr>{columns.map(([label])=><th key={label} scope="col">{t(label)}</th>)}</tr></thead>
      <tbody>{rows.map(row=><tr key={row.id||row.productId}>{columns.map(([label,render])=><td key={label}>{render(row)}</td>)}</tr>)}</tbody>
    </table></div>}
  </section>
}

export function MasterRecordDetails({moduleKey,record,onClose}) {
  const {roles=[]}=useOutletContext()||{}
  const {t,money,number,date,role,unit,error}=useI18n('operations')
  const dialog=useRef(null)
  const [reports,setReports]=useState({})
  const has=allowed=>roles.some(r=>allowed.includes(r))
  const canStock=has(stockRoles),canSales=has(salesRoles),canInvoice=has(invoiceRoles),canPayment=has(paymentRoles),canCredits=roles.includes('FINANCE')
  useEffect(()=>{const element=dialog.current;element.showModal();return()=>{if(element.open)element.close()}},[])
  useEffect(()=>{
    const controller=new AbortController()
    const recent='?page=0&size=100'
    const requests=[]
    if(moduleKey==='suppliers'&&canStock)requests.push(['purchases','/purchase-orders'+recent,row=>row.supplierId===record.id])
    if(moduleKey==='customers'&&canSales)requests.push(['sales','/sales-orders'+recent,row=>row.customerId===record.id])
    if(moduleKey==='customers'&&canInvoice)requests.push(['invoices','/invoices'+recent,row=>row.customerId===record.id])
    if(moduleKey==='customers'&&canPayment)requests.push(['payments','/payments'+recent,row=>row.customerId===record.id])
    if(moduleKey==='customers'&&canCredits)requests.push(['credits','/customers/'+encodeURIComponent(record.id)+'/credits',()=>true])
    if(moduleKey==='warehouses'&&canStock)requests.push(['stock','/inventory/stock-health?warehouseId='+encodeURIComponent(record.id),()=>true])
    setReports(Object.fromEntries(requests.map(([name])=>[name,{loading:true}])))
    for(const [name,path,filter] of requests){
      apiRequest(path,{signal:controller.signal}).then(result=>{
        if(!controller.signal.aborted)setReports(old=>({...old,[name]:{rows:(Array.isArray(result)?result:result.content||[]).filter(filter)}}))
      }).catch(cause=>{if(!controller.signal.aborted)setReports(old=>({...old,[name]:{error:cause.message}}))})
    }
    return()=>controller.abort()
  },[moduleKey,record.id,canStock,canSales,canInvoice,canPayment,canCredits])
  const sections={
    purchases:['Recent purchase orders',[['PO number',r=><bdi>{r.poNumber}</bdi>],['Order date',r=>date(r.orderDate)],['Expected delivery',r=>r.expectedDeliveryDate?date(r.expectedDeliveryDate):t('Unavailable')],['Subtotal',r=>money(r.subtotal)],['Status',r=><WorkflowBadge value={r.status}/>],['Items',r=><details><summary>{t('Recorded purchasing prices')}</summary>{r.items.map(item=><p key={item.id}><bdi>{item.productName} · {item.sku}</bdi> · {number(item.quantity)} × {money(item.unitCost)}</p>)}</details>]]],
    sales:['Recent sales orders',[['Order',r=><bdi>{r.orderNumber}</bdi>],['Date',r=>date(r.orderDate)],['Total',r=>money(r.totalAmount)],['Status',r=><WorkflowBadge value={r.status}/>]]],
    invoices:['Recent invoices',[['Invoice',r=><bdi>{r.number}</bdi>],['Due date',r=>date(r.dueDate)],['Total',r=>money(r.total)],['Outstanding balance',r=>money(r.outstanding)],['Status',r=><WorkflowBadge value={r.effectiveStatus??r.status}/>]]],
    payments:['Recent payments',[['Payment',r=><bdi>{r.number}</bdi>],['Date',r=>date(r.paymentDate)],['Amount',r=>money(r.amount)],['Unapplied',r=>money(r.unallocated)]]],
    credits:['Customer credits',[['Reference',r=><bdi>{r.number}</bdi>],['Original amount',r=>money(r.originalAmount)],['Unapplied credit',r=>money(r.remaining)]]],
    stock:['Warehouse stock',[['Product',r=><Link to={'/products/'+r.productId}><bdi>{r.sku} · {r.productName}</bdi></Link>],['Unit',r=>unit(r.unit)],['Physical sellable',r=>number(r.quantity)],['Reserved',r=>number(r.reservedQuantity)],['Available',r=>number(r.availableQuantity)],['Status',r=><WorkflowBadge value={r.status}/>]]],
  }
  function display(key){const value=record[key];if(value==null||value==='')return t('Unavailable');if(key==='creditLimit')return money(value);if(key==='paymentTermsDays')return number(value);if(key==='roles')return value.map(role).join('، ');if(typeof value==='boolean')return t(value?'Yes':'No');return <bdi>{value}</bdi>}
  return <dialog ref={dialog} className="modal procurement-dialog" aria-labelledby="master-record-title" onCancel={event=>{event.preventDefault();onClose()}}>
    <div className="modal-head"><h2 id="master-record-title"><bdi>{record.name||record.fullName||record.code}</bdi></h2></div>
    <dl className="procurement-items">{(masterFields[moduleKey]||[]).map(([key,label])=><div className="credit-metric" key={key}><dt>{t(label)}</dt><dd>{display(key)}</dd></div>)}</dl>
    {!!Object.keys(reports).length&&moduleKey!=='warehouses'&&<p className="procurement-note">{t('Recent history is limited to the first 100 authorized records per category. Recorded prices and dates are evidence, not future supplier commitments.')}</p>}
    {Object.entries(reports).map(([name,result])=>result.loading?<p role="status" key={name}>{t('Loading records…')}</p>:result.error?<p className="module-error" role="alert" key={name}>{error(result.error)}</p>:<RecentTable key={name} title={sections[name][0]} rows={result.rows} columns={sections[name][1]} t={t}/>)}
    <div className="modal-actions">
      {moduleKey==='warehouses'&&canStock&&<Link className="secondary-button" to={'/inventory/stock-health?warehouseId='+encodeURIComponent(record.id)}>{t('Stock health')}</Link>}
      {moduleKey==='warehouses'&&canStock&&<Link className="secondary-button" to={'/inventory?warehouseId='+encodeURIComponent(record.id)}>{t('Inventory ledger')}</Link>}
      {moduleKey==='suppliers'&&roles.includes('MANAGER')&&<Link className="secondary-button" to="/operations-research?procurement=supplier">{t('Compare recorded supplier prices')}</Link>}
      {moduleKey==='customers'&&has(paymentRoles)&&<Link className="secondary-button" to={'/analytics/intelligence?view=receivables&customer='+encodeURIComponent(record.id)}>{t('Receivables and sales history')}</Link>}
      <button type="button" className="secondary-button" onClick={onClose}>{t('Close')}</button>
    </div>
  </dialog>
}
