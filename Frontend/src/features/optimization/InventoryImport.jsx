import {useI18n} from '../../i18n/LocaleProvider'
import { useEffect, useRef, useState } from 'react'
import { apiRequest } from '../../services/api'

export function InventoryImport({ onImport, initialProduct }) {
  const {t:localizeUi}=useI18n('biSuite')
  const [query, setQuery] = useState('')
  const [products, setProducts] = useState(null)
  const [productId, setProductId] = useState('')
  const [busy, setBusy] = useState(false)
  const [message, setMessage] = useState('')
  const [error, setError] = useState('')
  const request = useRef(null)
  useEffect(() => () => request.current?.abort(), [])
  useEffect(() => {
    if (!initialProduct) return
    const controller = new AbortController()
    apiRequest('/products/'+encodeURIComponent(initialProduct),{signal:controller.signal}).then(product=>{
      if (!controller.signal.aborted && product.status==='ACTIVE') {
        setProducts([product]);setProductId(product.id);setQuery(product.sku)
      }
    }).catch(cause=>{if(!controller.signal.aborted)setError(cause.message)})
    return ()=>controller.abort()
  },[initialProduct])

  async function search() {
    const controller = new AbortController()
    request.current = controller
    setBusy(true)
    setProducts(null)
    setProductId('')
    setError('')
    setMessage('')
    try {
      const page = await apiRequest(`/products?q=${encodeURIComponent(query.trim())}&size=20`, { signal: controller.signal })
      if (controller.signal.aborted) return
      setProducts(page.content.filter(product => product.status === 'ACTIVE'))
      if (page.totalPages > 1) setMessage('Showing the first page. Search by a more specific name or SKU.')
    } catch (cause) {
      if (!controller.signal.aborted) setError(cause.message)
    } finally {
      if (!controller.signal.aborted) setBusy(false)
    }
  }

  async function importStock() {
    const product = products.find(row => row.id === productId)
    const controller = new AbortController()
    request.current = controller
    const options = { signal: controller.signal }
    setBusy(true)
    setError('')
    setMessage('')
    try {
      const [balances, warehouses, units] = await Promise.all([
        apiRequest(`/inventory/balances?productId=${encodeURIComponent(productId)}`, options),
        apiRequest('/warehouses/operational-options', options),
        apiRequest('/units', options),
      ])
      if (controller.signal.aborted) return
      const unit = units.find(row => row.id === product.unitId)
      if (!unit) throw new Error('The product unit could not be verified.')
      const available = new Map(balances.filter(row => row.productId === productId)
        .map(row => [row.warehouseId, row.availableQuantity]))
      const sources = warehouses.filter(row => available.has(row.id) && Number.isFinite(available.get(row.id))
        && available.get(row.id) > 0).map(row => ({
        name: `${row.code} · ${row.name}`.slice(0, 80).trimEnd(),
        capacity: String(available.get(row.id)),
      }))
      if (!sources.length) throw new Error('No eligible warehouse has visible available stock for this product.')
      if (sources.length > 30) throw new Error('This product has more than 30 eligible warehouses. Enter a subset manually.')
      onImport({ sources, quantityUnit: unit.code, integer: !unit.allowsDecimal },
        `${product.sku} · ${product.name} · stock read at ${new Date().toLocaleTimeString()}`)
    } catch (cause) {
      if (!controller.signal.aborted) setError(cause.message)
    } finally {
      if (!controller.signal.aborted) setBusy(false)
    }
  }

  return <details className="or-import" open={initialProduct ? true : undefined}>
    <summary>{localizeUi("Use available ERP stock")}</summary>
    <p>{localizeUi("Import one product’s visible available stock into a new scenario. Enter demand, eligible lanes and costs.")}</p>
    <div className="or-import-controls">
      <input aria-label={localizeUi("Find product by name or SKU")} placeholder={localizeUi("Product name or SKU")} value={query}
        maxLength={150} onChange={event => setQuery(event.target.value)}
        onKeyDown={event => {
          if (event.key === 'Enter') {
            event.preventDefault()
            if (!busy && query.trim()) search()
          }
        }} />
      <button type="button" className="secondary-button" disabled={busy || !query.trim()} onClick={search}>{localizeUi("Find product")}</button>
      {!!products?.length && <>
        <select aria-label={localizeUi("ERP product")} value={productId} onChange={event => setProductId(event.target.value)}>
          <option value="">{localizeUi("Choose a product…")}</option>
          {products.map(product => <option key={product.id} value={product.id}>{product.sku} · {product.name}</option>)}
        </select>
        <button type="button" className="secondary-button" disabled={busy || !productId} onClick={importStock}>{localizeUi("Start from stock")}</button>
      </>}
    </div>
    {busy && <p role="status">{localizeUi("Reading ERP data…")}</p>}
    {message && <p role="status">{message}</p>}
    {products?.length === 0 && <p role="status">{localizeUi("No active products on this page.")}</p>}
    {error && <p className="module-error" role="alert">{error}</p>}
  </details>
}
