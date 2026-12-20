import { useI18n } from '../../i18n/LocaleProvider'
import { useEffect, useRef, useState } from 'react'
import { Link, useOutletContext, useSearchParams } from 'react-router-dom'
import { apiRequest, listAllPages } from '../../services/api'
import { ReplenishmentPanel } from '../optimization/ReplenishmentPanel'
import { ProductCapacityRecommendation } from '../optimization/ProductCapacityRecommendation'
import { StockRiskRecommendation } from '../optimization/StockRiskRecommendation'

const balanceColumns = [['productId', 'Product'], ['warehouseId', 'Warehouse'], ['quantity', 'On hand'],
  ['reservedQuantity', 'Reserved'], ['availableQuantity', 'Available']]
const movementColumns = [['productId', 'Product'], ['warehouseId', 'Warehouse'], ['movementType', 'Movement'],
  ['quantityDelta', 'Quantity'], ['reason', 'Reason'], ['createdAt', 'Recorded']]
const transferColumns = [['sourceWarehouseId', 'Source'], ['destinationWarehouseId', 'Destination'],
  ['status', 'Status'], ['dispatchedAt', 'Dispatched'], ['postedAt', 'Received'], ['items', 'Items']]
const reorderColumns = [['productId', 'Product'], ['warehouseId', 'Warehouse'], ['availableQuantity', 'Available'],
  ['reorderLevel', 'Reorder level'], ['targetQuantity', 'Target'], ['suggestedReplenishment', 'Suggested'], ['lowStock', 'Status']]
const reviewColumns = [['productId', 'Product'], ['warehouseId', 'Warehouse'], ['quantity', 'Quantity'],
  ['direction', 'Direction'], ['reason', 'Reason'], ['status', 'Status']]
const paths = { reviews: '/adjustments', balances: '/balances', movements: '/movements', transfers: '/transfers', reorder: '/reorder-levels' }
const label = value => value.replaceAll('_', ' ').toLowerCase().replace(/^./, char => char.toUpperCase())
const actionTitle = { dispatch: 'Dispatch transfer', cancel: 'Cancel transfer', receive: 'Receive transfer', create: 'New transfer',
  adjustment: 'Request stock adjustment', approve: 'Approve stock adjustment', reorder: 'Set reorder level',
  reserve: 'Reserve stock', release: 'Approve release', revise: 'Revise quantities', close: 'Close transfer',
  investigate: 'Record discrepancy', propose: 'Propose resolution', confirm_source: 'Confirm source evidence',
  confirm_destination: 'Confirm destination evidence', approve_loss: 'Approve loss', resolve: 'Post disposition' }

export function InventoryPage() {
  const {t:tr,error:localError,number,money,date,status:localStatus}=useI18n('operations')
  const roles = useOutletContext()?.roles || []
  const warehouseOperator = roles.some(role=>['WAREHOUSE','SUPER_ADMIN'].includes(role))
  const manager = roles.some(role=>['MANAGER','SUPER_ADMIN'].includes(role))
  const canReadLedger = roles.some(role => ['ADMIN', 'MANAGER', 'PURCHASING', 'WAREHOUSE', 'FINANCE', 'SUPER_ADMIN'].includes(role))
  const mayAdjust = manager || warehouseOperator
  const views = ['balances', ...(canReadLedger ? ['movements'] : []), ...(mayAdjust || roles.includes('FINANCE') || roles.includes('SUPER_ADMIN') ? ['transfers'] : []),
    ...(warehouseOperator ? ['reviews'] : []),
    ...(mayAdjust || roles.includes('PURCHASING') ? ['reorder'] : [])]
  const [requestedView, setView] = useState('balances')
  const view = views.includes(requestedView) ? requestedView : 'balances'
  const [params]=useSearchParams()
  const [productId, setProductId] = useState(params.get('productId')||'')
  const [warehouseId, setWarehouseId] = useState(params.get('warehouseId')||'')
  const [page, setPage] = useState(0)
  const [revision, setRevision] = useState(0)
  const [data, setData] = useState(null)
  const [lookup, setLookup] = useState(null)
  const [lookupError, setLookupError] = useState('')
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const [operation, setOperation] = useState(null)

  useEffect(() => {
    let active = true
    Promise.all([listAllPages('/products'), apiRequest(canReadLedger ? '/warehouses' : '/warehouses/operational-options'),
      warehouseOperator ? apiRequest(roles.includes('SUPER_ADMIN')?'/warehouses':'/warehouses/assigned') : [],
      warehouseOperator ? apiRequest('/warehouses/operational-options') : []])
      .then(([products, warehouses, assigned, counterparts]) => {
        if (active) setLookup({ products, warehouses, assigned, counterparts })
      })
      .catch(cause => { if (active) setLookupError(cause.message) })
    return () => { active = false }
  }, [canReadLedger, warehouseOperator])

  useEffect(() => {
    const controller = new AbortController()
    const params = new URLSearchParams()
    if (!['transfers', 'reviews'].includes(view)) {
      if (productId) params.set('productId', productId)
      if (warehouseId) params.set('warehouseId', warehouseId)
    }
    if (view === 'movements') {
      params.set('page', page)
      params.set('size', '20')
      params.set('sort', 'createdAt,desc')
    }
    setData(null)
    setError('')
    apiRequest(`/inventory${paths[view]}?${params}`, { signal: controller.signal })
      .then(result => {
        if (controller.signal.aborted) return
        setData({ view, ...(view === 'movements' ? result : { content: view === 'reviews' ? result.map(review => ({ ...review.request, ...review })) : result }) })
      })
      .catch(cause => { if (!controller.signal.aborted) setError(cause.message) })
    return () => controller.abort()
  }, [view, page, productId, warehouseId, revision])

  const products = lookup?.products ?? []
  const warehouses = [...(lookup?.warehouses ?? []), ...(lookup?.counterparts ?? [])]
  const columns = view === 'balances'
    ? canReadLedger ? [...balanceColumns, ['averageCost', 'Average cost'], ['carryingValue', 'Carrying value'],
      ['valuationState', 'Valuation']]
      : balanceColumns.filter(([key]) => !['quantity', 'reservedQuantity'].includes(key))
    : view === 'movements' ? movementColumns : view === 'reorder' ? reorderColumns : view === 'reviews' ? reviewColumns : transferColumns
  const showActions = view === 'transfers' || (warehouseOperator && view === 'reviews')
  const currentData = data?.view === view ? data : null

  function cellText(row, key) {
    const value = row[key]
    if (key === 'productId') return products.find(product => product.id === value)?.name || value
    if (key.toLowerCase().endsWith('warehouseid')) return warehouses.find(warehouse => warehouse.id === value)?.name || value
    if (key === 'averageCost') return row.averageCostKnown ? number(value,{minimumFractionDigits:6,maximumFractionDigits:6}) : row.quantity === 0 ? '—' : 'Unknown'
    if (key === 'carryingValue') return value == null
      ? row.knownValueSubtotal == null ? tr('Unavailable') : tr('{amount} known subtotal',{amount:money(row.knownValueSubtotal)})
      : money(value)
    if (key === 'valuationState') return row.valuationHold || tr(value==='KNOWN'?'Complete':'No stock')
    if (key === 'lowStock') return tr(value?'Low stock':'Sufficient')
    if (key === 'items') return value.map(item =>
      `${products.find(product => product.id === item.productId)?.sku || item.productId} × ${item.quantity}`).join(', ')
    if (value == null) return '—'
    if (key.endsWith('At')) return date(value,{dateStyle:'medium',timeStyle:'short'})
    if (key === 'movementType' || key === 'status') return value === 'POSTED' ? tr('Received') : localStatus(value)
    return typeof value==='number'?number(value):String(value)
  }

  function open(action, record, caseId) {
    setNotice('')
    setOperation({ action, record, caseId })
  }

  return <div className="page-enter">
    <div className="page-heading">
      <div><h1>{tr("Inventory")}</h1><p>{canReadLedger ? tr("Review stock by warehouse and reconcile changes against the ledger.")
        : tr("Check available stock for a specific product and warehouse.")}</p></div>
      <div className="heading-actions">{canReadLedger&&<Link className="secondary-button" to={'/inventory/stock-health?'+new URLSearchParams(warehouseId?{warehouseId}:{})}>{tr('Stock health')}</Link>}
        {warehouseOperator && <button className="secondary-button" onClick={() => open('adjustment')}>{tr("Request adjustment")}</button>}
        {warehouseOperator && <button className="primary-button" onClick={() => open('create')}>{tr("New transfer")}</button>}
      </div>
    </div>
    <section className="panel module-panel" aria-label={tr("Inventory records")}>
      <div className="table-toolbar inventory-toolbar">
        <div className="toolbar-actions" aria-label={tr("Inventory views")}>
          {views.map(option => <button key={option} aria-pressed={view === option}
            className={view === option ? 'primary-button small-button' : 'secondary-button small-button'}
            onClick={() => { setView(option); setPage(0) }}>{option === 'reorder' ? tr("Reorder levels") : option === 'reviews' ? tr("Adjustment reviews") : tr(label(option))}</button>)}
        </div>
        <div className="toolbar-actions">
          {view === 'reorder' && warehouseOperator && <button className="secondary-button small-button" onClick={() => open('reorder')}>{tr("Set reorder level")}</button>}
          <button className="secondary-button small-button" onClick={() => setRevision(value => value + 1)}>{tr("Refresh")}</button>
        </div>
      </div>
      {!['transfers', 'reviews'].includes(view) && lookup && <div className="table-toolbar modal-fields inventory-toolbar">
        <label>{tr("Product")}<select value={productId} onChange={event => { setProductId(event.target.value); setPage(0) }}>
          <option value="">{tr("All products")}</option>
          {products.map(product => <option key={product.id} value={product.id}>{product.sku} · {product.name}</option>)}
        </select></label>
        <label>{tr("Warehouse")}<select value={warehouseId} onChange={event => { setWarehouseId(event.target.value); setPage(0) }}>
          <option value="">{tr("All warehouses")}</option>
          {lookup.warehouses.map(warehouse => <option key={warehouse.id} value={warehouse.id}>{warehouse.name}</option>)}
        </select></label>
      </div>}
      {(error || lookupError) && <p className="module-error" role="alert">{[error, lookupError].filter(Boolean).join(' ')}</p>}
      {view==='balances'&&productId&&roles.some(role=>['MANAGER','PURCHASING','SUPER_ADMIN'].includes(role))&&<section className="panel">
        <ReplenishmentPanel key={'replenishment-'+productId+'/'+warehouseId} productId={productId} warehouseId={warehouseId}/>
        {manager&&<Link className="secondary-button" to={'/operations-research?type=WAREHOUSE&productId='+encodeURIComponent(productId)}>{tr("Plan warehouse allocation")}</Link>}
        {manager&&<Link className="secondary-button" to={'/operations-research?procurement=rebalance&productId='+encodeURIComponent(productId)}>{tr("Plan stock rebalancing")}</Link>}
        {manager&&<Link className="secondary-button" to={'/operations-research?'+new URLSearchParams({resource:'transport',productId,warehouseId})}>{tr("Multi-product distribution planning")}</Link>}
        {manager&&<ProductCapacityRecommendation key={'capacity-'+productId+'/'+warehouseId} productId={productId} warehouseId={warehouseId}/>}
        {manager&&<StockRiskRecommendation key={'risk-'+productId+'/'+warehouseId} productId={productId} warehouseId={warehouseId}/>}
      </section>}
      {notice && <p className="procurement-success" role="status">{localError(notice)}</p>}
      <div className="table-scroll"><table className="data-table">
        <thead><tr>{columns.map(([key, title]) => <th key={key} scope="col">{tr(title)}</th>)}
          {showActions && <th scope="col">{tr("Actions")}</th>}</tr></thead>
        <tbody>{currentData?.content.length ? currentData.content.map(row => <tr key={row.id ?? `${row.productId}-${row.warehouseId}`}>
          {columns.map(([key]) => <td key={key}>{cellText(row, key)}</td>)}
          {showActions && <td><div className="toolbar-actions">
            {view === 'transfers' && <button className="secondary-button small-button"
              onClick={() => open('details', row)}>{tr("Transfer details")}</button>}
            {(row.allowedActions || (row.canApprove ? ['approve'] : [])).map(action => <button key={action}
              className="secondary-button small-button" onClick={() => open(action, row)}>{tr(actionTitle[action])}</button>)}
          </div></td>}
        </tr>) : <tr><td className="empty-cell" colSpan={columns.length + Number(showActions)}>
          {error ? tr("Unable to load records.") : currentData ? tr("No records found.") : tr("Loading records…")}
        </td></tr>}</tbody>
      </table></div>
      {view === 'movements' && <div className="table-footer">
        <span>{currentData?.totalElements ?? 0}{" "+tr("movements")}</span>
        <div>
          <button disabled={!currentData || page === 0} onClick={() => setPage(value => value - 1)}>{tr("Previous")}</button>
          <button disabled={!currentData || page + 1 >= currentData.totalPages} onClick={() => setPage(value => value + 1)}>{tr("Next")}</button>
        </div>
      </div>}
    </section>
    {operation?.action === 'details' && <TransferDetails record={operation.record} products={products}
      onClose={() => setOperation(null)} onCommand={open} />}
    {operation && operation.action !== 'details' && <StockDialog key={operation.action} {...operation} lookup={lookup} lookupError={lookupError}
      onClose={() => setOperation(null)} onSaved={message => {
        setOperation(null)
        setNotice(message)
        setView(['adjustment', 'approve'].includes(operation.action) ? 'reviews' : operation.action === 'reorder' ? 'reorder' : 'transfers')
        setPage(0)
        setRevision(value => value + 1)
      }}/>}
  </div>
}

function TransferDetails({ record, products, onClose, onCommand }) {
  const {t:tr,date,status:localStatus}=useI18n('operations')
  const dialog = useRef(null)
  useEffect(() => {
    const node = dialog.current
    node.showModal()
    return () => { if (node.open) node.close() }
  }, [])
  const product = id => {
    const line = record.items.find(item => item.id === id)
    return products.find(p => p.id === line?.productId)?.name || line?.productId
  }
  const dispatch = record.history?.find(event => event.action === 'DISPATCH')
  return <dialog className="modal procurement-dialog" ref={dialog} aria-labelledby="transfer-details" onCancel={onClose}>
    <div className="modal-head"><h2 id="transfer-details">{tr("Transfer details")}</h2></div>
    {record.hold && <p role="status">{record.hold}</p>}
    {record.legacyClassification && <p>{localStatus(record.legacyClassification)}</p>}
    <p>{localStatus(record.status)} {record.revision && '· Revision ' + record.revision}</p>
    {dispatch && <p>{tr("Custodian")+" "}{dispatch.evidence.custodian}{tr(". Handover evidence")+" "}{dispatch.evidence.evidence}.</p>}
    {record.custody?.length > 0 && <table className="data-table"><thead><tr>
      <th>{tr("Product")}</th><th>{tr("Reserved")}</th><th>{tr("Dispatched")}</th><th>{tr("Remaining")}</th><th>{tr("Custody value")}</th>
    </tr></thead><tbody>{record.custody.map(line => <tr key={line.lineId}>
      <td>{product(line.lineId)}</td><td>{line.reservedQuantity}</td><td>{line.shippedQuantity ?? '—'}</td>
      <td>{line.remainingQuantity ?? '—'}</td><td>{line.remainingValue == null ? '—' : 'EGP ' + line.remainingValue}</td>
    </tr>)}</tbody></table>}
    {record.discrepancies?.map(issue => <fieldset key={issue.id} className="procurement-line">
      <legend>{localStatus(issue.kind)} · {product(issue.lineId)}</legend>
      <p>{issue.quantity}{" "+tr("units · EGP")+" "}{issue.value} · {issue.resolved ? tr("Resolved") : tr("Open")}</p>
      <p>{issue.location} · {issue.evidence}</p>
      <div className="toolbar-actions">{issue.allowedActions.map(action => <button key={action}
        className="secondary-button small-button" onClick={() => onCommand(action.toLowerCase(), record, issue.id)}>
        {actionTitle[action.toLowerCase()]}
      </button>)}</div>
    </fieldset>)}
    {record.history?.length > 0 && <details><summary>{tr("Transfer history")}</summary><ul>
      {record.history.map(event => <li key={event.id}>
        {localStatus(event.action)} · {date(event.recordedAt,{dateStyle:'medium',timeStyle:'short'})}
        {event.evidence.evidence && ' · ' + event.evidence.evidence}
        {event.lines.map(line => <div key={line.lineId}>{product(line.lineId)} · {line.quantity}{" "+tr("units · EGP")+" "}{line.value}</div>)}
      </li>)}
    </ul></details>}
    <div className="modal-actions"><button className="secondary-button" onClick={onClose}>{tr("Back")}</button></div>
  </dialog>
}

function StockDialog({ action, record, caseId, lookup, lookupError, onClose, onSaved }) {
  const {t:tr,error:localError}=useI18n('operations')
  const dialog = useRef(null)
  const nextKey = useRef(1)
  const [lines, setLines] = useState([0])
  const [error, setError] = useState('')
  const [saving, setSaving] = useState(false)
  const [disposition, setDisposition] = useState('RECEIVE')
  const commandKey = useRef(null)
  const adjustment = action === 'adjustment'
  const creating = action === 'create'
  const approving = action === 'approve'
  const reorder = action === 'reorder'
  const hasFields = adjustment || creating || reorder
  const transferCommand = !hasFields && !approving && Boolean(record?.revision)
  const withQuantity = ['receive', 'investigate', 'revise'].includes(action)
  const evidenceRequired = transferCommand && !['reserve', 'release', 'revise'].includes(action)
  const products = lookup?.products.filter(product => product.status === 'ACTIVE') || []
  const assigned = lookup?.assigned.filter(warehouse => warehouse.operationalActive) ?? []
  const warehouses = creating ? lookup?.counterparts ?? [] : assigned
  const canSave = !hasFields || Boolean(products.length && assigned.length && warehouses.length >= (creating ? 2 : 1))

  useEffect(() => {
    const element = dialog.current
    element.showModal()
    return () => { if (element.open) element.close() }
  }, [])

  const productField = name => <label>{tr("Product")}<select name={name} required>
    <option value="">{tr("Select…")}</option>
    {products.map(product => <option key={product.id} value={product.id}>{product.sku} · {product.name}</option>)}
  </select></label>
  const warehouseField = (name, title) => <label>{title}<select name={name} required>
    <option value="">{tr("Select…")}</option>
    {warehouses.map(warehouse => <option key={warehouse.id} value={warehouse.id}>{warehouse.name}</option>)}
  </select></label>
  const quantityField = name => <label>{tr("Quantity")}<input name={name} type="number" min="0.001" step="0.001" required /></label>

  async function submit(event) {
    event.preventDefault()
    setError('')
    const fields = new FormData(event.currentTarget)
    let path = `/transfers/${record?.id}/${action}`
    let body
    let method = 'POST'
    if (approving) path = '/adjustments/' + record.id + '/approve'
    if (adjustment) {
      path = '/adjustments'
      body = Object.fromEntries(fields)
      body.reason = body.reason.trim()
      if (!body.reason) { setError('Enter a reason for the adjustment.'); return }
    }
    if (creating) {
      path = '/transfers'
      const items = lines.map(line => ({ productId: fields.get(`product-${line}`), quantity: fields.get(`quantity-${line}`) }))
      if (new Set(items.map(item => item.productId)).size !== items.length) {
        setError('Select a different product for each line.')
        return
      }
      const sourceWarehouseId = fields.get('sourceWarehouseId')
      const destinationWarehouseId = fields.get('destinationWarehouseId')
      if (sourceWarehouseId === destinationWarehouseId) {
        setError('Choose two different warehouses.')
        return
      }
      body = { sourceWarehouseId, destinationWarehouseId, items, notes: fields.get('notes').trim() || null }
    }
    if (reorder) {
      path = '/reorder-levels'
      method = 'PUT'
      body = { productId: fields.get('productId'), warehouseId: fields.get('warehouseId'),
        reorderLevel: fields.get('reorderLevel'), targetQuantity: fields.get('targetQuantity') || null }
    }
    if (transferCommand) {
      path = '/transfers/' + record.id + '/commands/' + action.toUpperCase()
      commandKey.current ||= crypto.randomUUID()
      const entered = withQuantity ? record.items.filter(line => fields.get('qty-' + line.id) || fields.get('reject-' + line.id))
        .map(line => ({ lineId: line.id, quantity: fields.get('qty-' + line.id) || '0',
          rejectedQuantity: fields.get('reject-' + line.id) || null })) : null
      if (withQuantity && !entered.length) { setError('Enter at least one line quantity.'); return }
      body = { commandId: commandKey.current, revision: record.revision, caseId, lines: entered,
        evidence: fields.get('evidence') || null, custodian: fields.get('custodian') || null,
        location: fields.get('location') || null, kind: fields.get('kind') || null,
        disposition: fields.get('disposition') || null, financeReviewerId: fields.get('financeReviewerId') || null }
    }
    setSaving(true)
    try {
      const result = await apiRequest(`/inventory${path}`, { method, body: body && JSON.stringify(body) })
      const status = result.status === 'POSTED' ? 'received' : result.status?.replaceAll('_', ' ').toLowerCase()
      onSaved(adjustment ? 'Adjustment submitted for review.' : approving ? 'Adjustment approved and posted.' : reorder ? 'Reorder level saved.' : `Transfer ${status}.`)
    } catch (cause) {
      setError(cause.message)
    } finally { setSaving(false) }
  }

  return <dialog ref={dialog} className="modal procurement-dialog" aria-labelledby="stock-dialog-title"
    onCancel={event => { event.preventDefault(); if (!saving) onClose() }}>
    <form onSubmit={submit}>
      <div className="modal-head"><h2 id="stock-dialog-title">{tr(actionTitle[action])}</h2></div>
      {hasFields && !canSave && <p className="procurement-note">
        {lookupError || (lookup ? tr("Active products and warehouses are required.") : tr("Loading products and warehouses…"))}
      </p>}
      {adjustment && canSave && <div className="modal-fields">
        {productField('productId')}{warehouseField('warehouseId', 'Warehouse')}{quantityField('quantity')}
        <label>{tr("Direction")}<select name="direction" required><option value="IN">{tr("Increase")}</option><option value="OUT">{tr("Decrease")}</option></select></label>
        <label>{tr("Reason")}<input name="reason" required maxLength={500} /></label>
      </div>}
      {reorder && canSave && <div className="modal-fields">
        {productField('productId')}{warehouseField('warehouseId', 'Warehouse')}
        <label>{tr("Reorder level")}<input name="reorderLevel" type="number" min="0" step="0.001" required /></label>
        <label>{tr("Target quantity")}<input name="targetQuantity" type="number" min="0" step="0.001" /></label>
      </div>}
      {creating && canSave && <>
        <div className="modal-fields">
          {warehouseField('sourceWarehouseId', 'Source warehouse')}
          {warehouseField('destinationWarehouseId', 'Destination warehouse')}
          <label>{tr("Notes")}<input name="notes" maxLength={500} /></label>
        </div>
        {lines.map((line, index) => <fieldset key={line} className="procurement-line modal-fields">
          <legend>{tr("Item")+" "}{index + 1}</legend>
          {productField(`product-${line}`)}{quantityField(`quantity-${line}`)}
          {lines.length > 1 && <button type="button" className="secondary-button"
            onClick={() => setLines(current => current.filter(key => key !== line))}>{tr("Remove item")+" "}{index + 1}</button>}
        </fieldset>)}
        <button type="button" className="secondary-button" onClick={() => {
          const key = nextKey.current++
          setLines(current => [...current, key])
        }}>{tr("Add item")}</button>
      </>}
      {transferCommand && <div className="modal-fields">
        {withQuantity && record.items.map(line => <div key={line.id} className="procurement-line modal-fields">
          <label>{products.find(p => p.id === line.productId)?.name || line.productId}
            <input type="number" name={'qty-' + line.id} min="0" step="0.001"
              defaultValue={action === 'revise' ? line.quantity : undefined} />
          </label>
          {action === 'receive' && <label>{tr("Rejected or damaged quantity")+" "}<input type="number" name={'reject-' + line.id} min="0" step="0.001" /></label>}
        </div>)}
        {['receive', 'investigate'].includes(action) && <>
          <label>{tr("Discrepancy type")}<select name="kind" required={action === 'investigate'}>
            <option value="">{tr("Select if needed")}</option>
            {(action === 'receive' ? ['DAMAGED', 'REJECTED'] : ['SHORT', 'DAMAGED', 'REJECTED', 'MISSING', 'UNKNOWN_CUSTODY'])
              .map(kind => <option key={kind} value={kind}>{label(kind)}</option>)}
          </select></label>
          <label>{tr("Location or last known custody")}<input name="location" required={action === 'investigate'} maxLength={240} /></label>
        </>}
        {action === 'dispatch' && <label>{tr("Named custodian")}<input name="custodian" required maxLength={240} /></label>}
        {action === 'propose' && <>
          <label>{tr("Disposition")}<select name="disposition" value={disposition} onChange={event => setDisposition(event.target.value)}>
            <option value="RECEIVE">{tr("Verified destination receipt")}</option>
            <option value="RETURN">{tr("Return to source")}</option>
            <option value="LOSS">{tr("Documented loss or damage disposition")}</option>
          </select></label>
          {disposition === 'LOSS' && <label>{tr("Independent Finance reviewer")}<select name="financeReviewerId" required>
            <option value="">{tr("Select reviewer")}</option>
            {record.financeReviewers.map(reviewer => <option key={reviewer.id} value={reviewer.id}>{reviewer.name}</option>)}
          </select></label>}
        </>}
        {(evidenceRequired || action === 'revise') && <label>{action === 'revise' ? tr("Updated notes") : tr("Evidence or reason")}
          <input name="evidence" required={evidenceRequired} maxLength={500} /></label>}
      </div>}
      {!hasFields && !transferCommand && <p className="procurement-note">{{
        dispatch: 'Dispatching deducts stock from the source warehouse.',
        receive: 'Receiving adds the dispatched stock to the destination warehouse.',
        cancel: 'Cancel this draft transfer?',
        approve: 'Approve and post this adjustment to the stock ledger?',
      }[action]}</p>}
      {error && <p className="error-text" role="alert">{localError(error)}</p>}
      <div className="modal-actions">
        <button type="button" className="secondary-button" disabled={saving} onClick={onClose}>{tr("Back")}</button>
        <button className="primary-button" disabled={saving || !canSave}>
          {saving ? tr("Saving…") : creating ? tr("Save draft") : adjustment ? tr("Submit for review") : actionTitle[action]}
        </button>
      </div>
    </form>
  </dialog>
}
