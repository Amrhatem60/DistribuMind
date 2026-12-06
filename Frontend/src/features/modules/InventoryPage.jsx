import { useEffect, useRef, useState } from 'react'
import { useOutletContext } from 'react-router-dom'
import { apiRequest, listAllPages } from '../../services/api'

const balanceColumns = [['productId', 'Product'], ['warehouseId', 'Warehouse'], ['quantity', 'On hand'],
  ['reservedQuantity', 'Reserved'], ['availableQuantity', 'Available']]
const movementColumns = [['productId', 'Product'], ['warehouseId', 'Warehouse'], ['movementType', 'Movement'],
  ['quantityDelta', 'Quantity'], ['reason', 'Reason'], ['createdAt', 'Recorded']]
const transferColumns = [['sourceWarehouseId', 'Source'], ['destinationWarehouseId', 'Destination'],
  ['status', 'Status'], ['dispatchedAt', 'Dispatched'], ['postedAt', 'Received'], ['items', 'Items']]
const reorderColumns = [['productId', 'Product'], ['warehouseId', 'Warehouse'], ['availableQuantity', 'Available'],
  ['reorderLevel', 'Reorder level'], ['targetQuantity', 'Target'], ['suggestedReplenishment', 'Suggested'], ['lowStock', 'Status']]
const paths = { balances: '/balances', movements: '/movements', transfers: '/transfers', reorder: '/reorder-levels' }
const dateTime = new Intl.DateTimeFormat(undefined, { dateStyle: 'medium', timeStyle: 'short', timeZone: 'Africa/Cairo' })
const label = value => value.replaceAll('_', ' ').toLowerCase().replace(/^./, char => char.toUpperCase())
const transferActions = { DRAFT: ['dispatch', 'cancel'], IN_TRANSIT: ['receive'] }
const actionTitle = { dispatch: 'Dispatch transfer', cancel: 'Cancel transfer', receive: 'Receive transfer', create: 'New transfer',
  adjustment: 'Adjust stock', reorder: 'Set reorder level' }

export function InventoryPage() {
  const roles = useOutletContext()?.roles || []
  const warehouseOperator = roles.includes('WAREHOUSE')
  const manager = roles.includes('MANAGER')
  const canReadLedger = roles.some(role => ['ADMIN', 'MANAGER', 'PURCHASING', 'WAREHOUSE', 'FINANCE'].includes(role))
  const mayAdjust = manager || warehouseOperator
  const views = ['balances', ...(canReadLedger ? ['movements'] : []), ...(mayAdjust ? ['transfers'] : []),
    ...(mayAdjust || roles.includes('PURCHASING') ? ['reorder'] : [])]
  const [requestedView, setView] = useState('balances')
  const view = views.includes(requestedView) ? requestedView : 'balances'
  const [productId, setProductId] = useState('')
  const [warehouseId, setWarehouseId] = useState('')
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
    Promise.all([listAllPages('/products'), apiRequest('/warehouses')])
      .then(([products, warehouses]) => { if (active) setLookup({ products, warehouses }) })
      .catch(cause => { if (active) setLookupError(cause.message) })
    return () => { active = false }
  }, [])

  useEffect(() => {
    const controller = new AbortController()
    const params = new URLSearchParams()
    if (view !== 'transfers') {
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
        setData({ view, ...(view === 'movements' ? result : { content: result }) })
      })
      .catch(cause => { if (!controller.signal.aborted) setError(cause.message) })
    return () => controller.abort()
  }, [view, page, productId, warehouseId, revision])

  const products = lookup?.products ?? []
  const warehouses = lookup?.warehouses ?? []
  const columns = view === 'balances'
    ? [...balanceColumns, ...(canReadLedger ? [['averageCost', 'Average cost']] : [])]
    : view === 'movements' ? movementColumns : view === 'reorder' ? reorderColumns : transferColumns
  const showActions = view === 'transfers' && warehouseOperator
  const currentData = data?.view === view ? data : null

  function cellText(row, key) {
    const value = row[key]
    if (key === 'productId') return products.find(product => product.id === value)?.name || value
    if (key.toLowerCase().endsWith('warehouseid')) return warehouses.find(warehouse => warehouse.id === value)?.name || value
    if (key === 'averageCost' && !row.averageCostKnown) return 'Unknown'
    if (key === 'lowStock') return value ? 'Low stock' : 'Sufficient'
    if (key === 'items') return value.map(item =>
      `${products.find(product => product.id === item.productId)?.sku || item.productId} × ${item.quantity}`).join(', ')
    if (value == null) return '—'
    if (key.endsWith('At')) return dateTime.format(new Date(value))
    if (key === 'movementType' || key === 'status') return value === 'POSTED' ? 'Received' : label(value)
    return String(value)
  }

  function open(action, record) {
    setNotice('')
    setOperation({ action, record })
  }

  return <div className="page-enter">
    <div className="page-heading">
      <div><h1>Inventory</h1><p>Review stock by warehouse and reconcile changes against the ledger.</p></div>
      <div className="heading-actions">
        {(warehouseOperator || manager) && <button className="secondary-button" onClick={() => open('adjustment')}>Adjust stock</button>}
        {warehouseOperator && <button className="primary-button" onClick={() => open('create')}>New transfer</button>}
      </div>
    </div>
    <section className="panel module-panel" aria-label="Inventory records">
      <div className="table-toolbar inventory-toolbar">
        <div className="toolbar-actions" aria-label="Inventory views">
          {views.map(option => <button key={option} aria-pressed={view === option}
            className={view === option ? 'primary-button small-button' : 'secondary-button small-button'}
            onClick={() => { setView(option); setPage(0) }}>{option === 'reorder' ? 'Reorder levels' : label(option)}</button>)}
        </div>
        <div className="toolbar-actions">
          {view === 'reorder' && mayAdjust && <button className="secondary-button small-button" onClick={() => open('reorder')}>Set reorder level</button>}
          <button className="secondary-button small-button" onClick={() => setRevision(value => value + 1)}>Refresh</button>
        </div>
      </div>
      {view !== 'transfers' && lookup && <div className="table-toolbar modal-fields inventory-toolbar">
        <label>Product<select value={productId} onChange={event => { setProductId(event.target.value); setPage(0) }}>
          <option value="">All products</option>
          {products.map(product => <option key={product.id} value={product.id}>{product.sku} · {product.name}</option>)}
        </select></label>
        <label>Warehouse<select value={warehouseId} onChange={event => { setWarehouseId(event.target.value); setPage(0) }}>
          <option value="">All warehouses</option>
          {warehouses.map(warehouse => <option key={warehouse.id} value={warehouse.id}>{warehouse.name}</option>)}
        </select></label>
      </div>}
      {(error || lookupError) && <p className="module-error" role="alert">{[error, lookupError].filter(Boolean).join(' ')}</p>}
      {notice && <p className="procurement-success" role="status">{notice}</p>}
      <div className="table-scroll"><table className="data-table">
        <thead><tr>{columns.map(([key, title]) => <th key={key} scope="col">{title}</th>)}
          {showActions && <th scope="col">Actions</th>}</tr></thead>
        <tbody>{currentData?.content.length ? currentData.content.map(row => <tr key={row.id ?? `${row.productId}-${row.warehouseId}`}>
          {columns.map(([key]) => <td key={key}>{cellText(row, key)}</td>)}
          {showActions && <td><div className="toolbar-actions">
            {(transferActions[row.status] || []).map(action => <button key={action}
              className="secondary-button small-button" onClick={() => open(action, row)}>{actionTitle[action]}</button>)}
          </div></td>}
        </tr>) : <tr><td className="empty-cell" colSpan={columns.length + Number(showActions)}>
          {error ? 'Unable to load records.' : currentData ? 'No records found.' : 'Loading records…'}
        </td></tr>}</tbody>
      </table></div>
      {view === 'movements' && <div className="table-footer">
        <span>{currentData?.totalElements ?? 0} movements</span>
        <div>
          <button disabled={!currentData || page === 0} onClick={() => setPage(value => value - 1)}>Previous</button>
          <button disabled={!currentData || page + 1 >= currentData.totalPages} onClick={() => setPage(value => value + 1)}>Next</button>
        </div>
      </div>}
    </section>
    {operation && <StockDialog {...operation} lookup={lookup} lookupError={lookupError}
      onClose={() => setOperation(null)} onSaved={message => {
        setOperation(null)
        setNotice(message)
        setView(operation.action === 'adjustment' ? 'balances' : operation.action === 'reorder' ? 'reorder' : 'transfers')
        setPage(0)
        setRevision(value => value + 1)
      }}/>}
  </div>
}

function StockDialog({ action, record, lookup, lookupError, onClose, onSaved }) {
  const dialog = useRef(null)
  const nextKey = useRef(1)
  const [lines, setLines] = useState([0])
  const [error, setError] = useState('')
  const [saving, setSaving] = useState(false)
  const adjustment = action === 'adjustment'
  const creating = action === 'create'
  const reorder = action === 'reorder'
  const hasFields = adjustment || creating || reorder
  const products = lookup?.products.filter(product => product.status === 'ACTIVE') || []
  const warehouses = lookup?.warehouses.filter(warehouse => warehouse.active) || []
  const canSave = !hasFields || Boolean(products.length && warehouses.length >= (creating ? 2 : 1))

  useEffect(() => {
    const element = dialog.current
    element.showModal()
    return () => { if (element.open) element.close() }
  }, [])

  const productField = name => <label>Product<select name={name} required>
    <option value="">Select…</option>
    {products.map(product => <option key={product.id} value={product.id}>{product.sku} · {product.name}</option>)}
  </select></label>
  const warehouseField = (name, title) => <label>{title}<select name={name} required>
    <option value="">Select…</option>
    {warehouses.map(warehouse => <option key={warehouse.id} value={warehouse.id}>{warehouse.name}</option>)}
  </select></label>
  const quantityField = name => <label>Quantity<input name={name} type="number" min="0.001" step="0.001" required /></label>

  async function submit(event) {
    event.preventDefault()
    setError('')
    const fields = new FormData(event.currentTarget)
    let path = `/transfers/${record?.id}/${action}`
    let body
    let method = 'POST'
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
    setSaving(true)
    try {
      const result = await apiRequest(`/inventory${path}`, { method, body: body && JSON.stringify(body) })
      const status = result.status === 'POSTED' ? 'received' : result.status?.replaceAll('_', ' ').toLowerCase()
      onSaved(adjustment ? 'Stock adjustment posted.' : reorder ? 'Reorder level saved.' : `Transfer ${status}.`)
    } catch (cause) {
      setError(cause.message)
    } finally { setSaving(false) }
  }

  return <dialog ref={dialog} className="modal procurement-dialog" aria-labelledby="stock-dialog-title"
    onCancel={event => { event.preventDefault(); if (!saving) onClose() }}>
    <form onSubmit={submit}>
      <div className="modal-head"><h2 id="stock-dialog-title">{actionTitle[action]}</h2></div>
      {hasFields && !canSave && <p className="procurement-note">
        {lookupError || (lookup ? 'Active products and warehouses are required.' : 'Loading products and warehouses…')}
      </p>}
      {adjustment && canSave && <div className="modal-fields">
        {productField('productId')}{warehouseField('warehouseId', 'Warehouse')}{quantityField('quantity')}
        <label>Direction<select name="direction" required><option value="IN">Increase</option><option value="OUT">Decrease</option></select></label>
        <label>Reason<input name="reason" required maxLength={500} /></label>
      </div>}
      {reorder && canSave && <div className="modal-fields">
        {productField('productId')}{warehouseField('warehouseId', 'Warehouse')}
        <label>Reorder level<input name="reorderLevel" type="number" min="0" step="0.001" required /></label>
        <label>Target quantity<input name="targetQuantity" type="number" min="0" step="0.001" /></label>
      </div>}
      {creating && canSave && <>
        <div className="modal-fields">
          {warehouseField('sourceWarehouseId', 'Source warehouse')}
          {warehouseField('destinationWarehouseId', 'Destination warehouse')}
          <label>Notes<input name="notes" maxLength={500} /></label>
        </div>
        {lines.map((line, index) => <fieldset key={line} className="procurement-line modal-fields">
          <legend>Item {index + 1}</legend>
          {productField(`product-${line}`)}{quantityField(`quantity-${line}`)}
          {lines.length > 1 && <button type="button" className="secondary-button"
            onClick={() => setLines(current => current.filter(key => key !== line))}>Remove item {index + 1}</button>}
        </fieldset>)}
        <button type="button" className="secondary-button" onClick={() => {
          const key = nextKey.current++
          setLines(current => [...current, key])
        }}>Add item</button>
      </>}
      {!hasFields && <p className="procurement-note">{{
        dispatch: 'Dispatching deducts stock from the source warehouse.',
        receive: 'Receiving adds the dispatched stock to the destination warehouse.',
        cancel: 'Cancel this draft transfer?',
      }[action]}</p>}
      {error && <p className="error-text" role="alert">{error}</p>}
      <div className="modal-actions">
        <button type="button" className="secondary-button" disabled={saving} onClick={onClose}>Back</button>
        <button className="primary-button" disabled={saving || !canSave}>
          {saving ? 'Saving…' : creating ? 'Save draft' : adjustment ? 'Post adjustment' : actionTitle[action]}
        </button>
      </div>
    </form>
  </dialog>
}
