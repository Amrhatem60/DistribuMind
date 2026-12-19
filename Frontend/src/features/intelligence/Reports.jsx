import { useI18n } from '../../i18n/LocaleProvider'
import { useState } from 'react'
import { Metrics, Panel, Table, Trend, useReportFormat } from './reportUi'

export function BusinessReport({ data, filters }) {
  const {t:bt}=useI18n('biSuite')
  const { money, qty, pct } = useReportFormat()
  const { sales, inventory, procurement, delivery } = data
  return <>
    <Panel title={bt("Sales performance")} detail={`Issued invoices less posted credits. Growth compares ${sales.previousFrom} through ${sales.previousTo}, a period of the same length.`}>
      <Metrics items={[['Net invoiced sales', money(sales.current.net)], ['Prior-period sales', money(sales.previous.net)],
        ['Comparable growth', pct(sales.growth)], ['Posted credit notes', money(sales.current.credits)]]} />
      {sales.unattributedProducts && <p className="bi-notice">{bt("Some credits or invoice adjustments lack reliable product attribution.")}</p>}
      <Trend rows={sales.daily} series={[[ 'net', 'Net invoiced sales' ]]} />
      <details><summary>{bt("Daily sales and invoiced quantities")}</summary>
        <Table columns={['Date', 'Net sales']} rows={sales.daily.map((r) => [r.date, r.date, money(r.net)])} />
        <Table columns={['Unit', 'Invoiced quantity before returns']} rows={sales.quantities.map((r) => [r.unit, r.unit, qty(r.quantity)])} />
      </details>
    </Panel>
    <RankView sales={sales} financial={false} />
    <Panel title={bt("Inventory and stock health")} detail={bt("Current sellable warehouse balances and recorded carrying values. Historical movements count ledger entries by direction.")}>
      <Metrics items={[['Inventory carrying value', money(inventory.valuation.carrying_value)],
        ['Known carrying value', money(inventory.valuation.known_value)], ['Balances missing valuation', qty(inventory.valuation.missing_value)]]} />
      <div className="bi-columns">
        <Table columns={['Unit', 'Physical', 'Reserved', 'Available']} rows={inventory.quantities.map((r) => [r.unit, r.unit, qty(r.physical), qty(r.reserved), qty(r.available)])} />
        <Table columns={['Stock health', 'Balances']} rows={inventory.health.map((r) => [r.status, r.status.replaceAll('_', ' '), qty(r.balances)])} />
      </div>
      <Trend rows={inventory.movements} dateKey="day" format={qty} series={[[ 'inbound', 'Inbound entries' ], [ 'outbound', 'Outbound entries' ]]} />
      <details><summary>{bt("Stock health by product and warehouse")}</summary>
        <Table columns={['SKU', 'Product', 'Warehouse', 'Unit', 'Available', 'Reorder level', 'Stock health']}
          rows={inventory.stockAlerts.map((r) => [`${r.product_id}-${r.warehouse_id}`, r.sku, r.product_name, r.warehouse_name,
            r.unit, qty(r.available), qty(r.reorder_level), r.status.replaceAll('_', ' ')])} />
      </details>
      <details><summary>{bt("Slow-moving available stock")}</summary>
        <p>{bt("Recorded at least 90 days ago with no sales issue in the past 90 days. Up to 100 product and warehouse balances.")}</p>
        <Table columns={['SKU', 'Product', 'Warehouse', 'Physical', 'Last recorded sales issue']} rows={inventory.slowMoving.map((r) => [
          `${r.sku}-${r.warehouse}`, r.sku, r.product, r.warehouse, `${qty(r.quantity)} ${r.unit}`, r.last_sale || 'None recorded'
        ])} />
      </details>
    </Panel>
    <Panel title={bt("Procurement")} detail={bt("Posted accepted receipts net of recorded compensation. Open purchase orders show outstanding commercial commitments.")}>
      <Trend rows={procurement.receipts} dateKey="day" series={[[ 'received_value', 'Net accepted receipt value' ]]} />
      <div className="bi-columns">
        <Table columns={['Receipt date', 'Posted receipts', 'Net accepted value']} rows={procurement.receipts.map((r) => [r.day, r.day, qty(r.receipts), money(r.received_value)])} />
        <Table columns={['Unit', 'Active receiving authority remaining']} rows={procurement.siteReceivingAuthority.map((r) => [r.unit, r.unit, qty(r.remaining)])} />
      </div>
      {procurement.suppliers && <Table columns={['Supplier', 'Unit', 'Net accepted', 'Net received value']} rows={procurement.suppliers.map((r) => [
        `${r.id}-${r.unit}`, r.supplier, r.unit, qty(r.accepted), money(r.received_value)
      ])} />}
      {filters.warehouse ? <p className="bi-notice">{bt("Company-wide purchase commitments are available when all warehouses are selected.")}</p>
        : <Table columns={['Supplier', 'Unit', 'Open orders', 'Ordered', 'Received', 'Accepted', 'Outstanding', 'Commitment']}
          rows={procurement.commitments.map((r) => [`${r.id}-${r.unit}`, r.supplier, r.unit, qty(r.orders), qty(r.ordered), qty(r.received),
            qty(r.accepted), qty(r.outstanding), money(r.commitment)])} />}
    </Panel>
    <Panel title={bt("Delivery performance")} detail={bt("Verified delivery stops by planned date. On-time counts use the recorded delivery date. Product selection does not filter stops.")}>
      <Table columns={['Planned date', 'Delivered', 'On time', 'Failed', 'Outstanding']} rows={delivery.map((r) => [
        r.day, r.day, qty(r.delivered), qty(r.on_time), qty(r.failed), qty(r.outstanding)
      ])} />
    </Panel>
  </>
}

function RankView({ sales, financial }) {
  const {t:bt}=useI18n('biSuite')
  const { money, qty, pct } = useReportFormat()
  const [dimension, setDimension] = useState('products')
  return <Panel title={financial ? bt("Profitability rankings") : bt("Sales rankings")} detail={bt("Up to 100 rows by attributable net sales. Concentration divides each positive segment by the selected net sales total.")}>
    <label className="bi-inline">{bt("Group by")}<select value={dimension} onChange={(event) => setDimension(event.target.value)}>
      <option value="products">{bt("Product")}</option><option value="customers">{bt("Customer")}</option><option value="warehouses">{bt("Warehouse")}</option>
    </select></label>
    <Table columns={financial ? ['Name', 'Net sales', 'Recorded COGS', 'Gross contribution', 'Margin', 'Unknown cost entries']
      : ['Name', 'Invoiced sales', 'Posted credits', 'Net sales', 'Concentration']}
    rows={sales[dimension].map(({ id, name, amounts, concentration }) => financial
      ? [id || name, name, money(amounts.net), money(amounts.cost), money(amounts.contribution), pct(amounts.margin), qty(amounts.missingCost)]
      : [id || name, name, money(amounts.billed), money(amounts.credits), money(amounts.net), pct(concentration)])} />
  </Panel>
}

export function ProfitabilityReport({ sales }) {
  const {t:bt}=useI18n('biSuite')
  const { money, qty, pct } = useReportFormat()
  const value = sales.current
  return <>
    <Panel title={bt("Gross contribution")} detail={bt("Net invoiced sales less captured fulfilment COGS, with recorded credits and sellable return cost reversals.")}>
      <Metrics items={[['Net sales', money(value.net)], ['Recognized COGS', money(value.cost)], ['Gross contribution', money(value.contribution)],
        ['Contribution margin', pct(value.margin)], ['Unknown cost entries', qty(value.missingCost), `${qty(value.invoiceLines)} invoice lines and ${qty(value.adjustments)} adjustment records`]]} />
      <p className="bi-notice">{bt("Contribution excludes operating expenses. Historical costs come from fulfilment and inventory transactions. Missing cost or product credit attribution can make adjusted results unavailable.")}</p>
      <Trend rows={sales.daily} series={[[ 'net', 'Net sales' ], [ 'contribution', 'Gross contribution' ]]} />
      <details><summary>{bt("Daily profitability figures")}</summary><Table columns={['Date', 'Net sales', 'Gross contribution', 'Unknown cost entries']}
        rows={sales.daily.map((r) => [r.date, r.date, money(r.net), money(r.contribution), qty(r.missingCost)])} /></details>
    </Panel>
    <RankView sales={sales} financial />
  </>
}

export function ReceivablesReport({ data, filters }) {
  const {t:bt}=useI18n('biSuite')
  const { money, qty, pct } = useReportFormat()
  const [reviewThreshold, setReviewThreshold] = useState('')
  const ar = data.receivables
  const credit = data.credit
  const creditUsed = credit?.account
  return <>
    <Panel title={bt("Open receivables")} detail={`Current balances as of ${data.asOf}. Based on issued invoices, active payment allocations, posted credits and invoice due dates. Product and activity-period filters do not affect current receivables.`}>
      <Metrics items={[['Outstanding', money(ar.outstanding)], ['Overdue', money(ar.overdue)], ['Overdue ratio', pct(ar.overduePercent)], ['Open invoices', qty(ar.invoiceCount)]]} />
      <div className="bi-columns">
        <Table columns={['Days overdue', 'Outstanding']} rows={Object.entries(ar.aging).map(([label, total]) => [label, label, money(total)])} />
        <Table columns={['Due in next 30 days', 'Expected collection']} rows={Object.entries(ar.upcoming).map(([day, value]) => [day, day, money(value)])} />
      </div>
      <div className="bi-columns">
        <Table columns={['Customer', 'Outstanding']} rows={ar.customers.map((r) => [r.id, r.name, money(r.outstanding)])} />
        <Table columns={['Warehouse', 'Outstanding']} rows={ar.warehouses.map((r) => [r.id || r.name, r.name, money(r.outstanding)])} />
      </div>
      <details><summary>{bt("Open invoice balances")}</summary>
        <Table columns={['Invoice', 'Customer', 'Warehouse', 'Due date', 'Outstanding']} rows={ar.invoices.map((r) => [
          r.id, r.number, r.customerName, r.warehouseName || 'Unattributed', r.dueDate, money(r.outstanding)
        ])} />
      </details>
    </Panel>
    <Panel title={bt("Credit position")} detail={bt("Company-wide exposure from the existing credit service. Includes open issued balances and uninvoiced commitments net of applicable prepayments.")}>
      {creditUsed ? <>
        <Metrics items={[['Credit limit', money(creditUsed.creditLimit)], ['Current exposure', money(creditUsed.exposure)],
          ['Available credit', money(creditUsed.remainingCredit)], ['Credit utilization', pct(credit.utilization)],
          ['Uninvoiced commitments', money(creditUsed.uninvoicedCommitments)]]} />
        {creditUsed.remainingCredit < 0 && <p className="bi-notice">{bt("Current exposure exceeds the approved credit limit.")}</p>}
        {creditUsed.remainingCredit === 0 && creditUsed.creditLimit > 0 && <p className="bi-notice">{bt("Current exposure has reached the approved credit limit.")}</p>}
        <label className="bi-inline">{bt("Review threshold (%)")}<input type="number" min="0" max="100" step="any" value={reviewThreshold}
          onChange={(event) => setReviewThreshold(event.target.value)} placeholder={bt("Optional")} /></label>
        {reviewThreshold !== '' && Number(reviewThreshold) >= 0 && Number(reviewThreshold) <= 100 &&
          credit.utilization != null && credit.utilization >= Number(reviewThreshold) && credit.utilization < 100 &&
          <p className="bi-notice">{bt("This customer’s utilization meets the entered review threshold.")}</p>}
      </> : <p className="bi-empty">{bt("Choose a customer to view their approved limit and utilization.")}</p>}
    </Panel>
    <Panel title={bt("Recorded customer receipts")} detail={bt("Payment date determines the receipt period. Applied and unapplied amounts reflect current allocation of those receipts. Product selection does not filter customer cash.")}>
      {filters.warehouse ? <p className="bi-notice">{bt("Customer payments can cover several warehouses. Select all warehouses to see receipts.")}</p>
        : <>
          <Metrics items={[[ 'Recorded receipts', money(data.cash.received)], ['Allocated currently', money(data.cash.allocated)],
            ['Unapplied currently', money(data.cash.unapplied)], ['Receipt allocation share', pct(data.cash.allocationPercent)]]} />
          <Table columns={['Payment date', 'Recorded receipts', 'Allocated currently', 'Unapplied currently']} rows={data.cash.days.map((r) => [
            r.day, r.day, money(r.received), money(r.allocated), money(r.unapplied)
          ])} />
        </>}
    </Panel>
    <Panel title={bt("Working capital coverage")} detail={bt("Expected collections appear in open receivables. Procurement commitments appear in Business analytics. Hypothetical cash flows are entered in Time value of money.")}>
      <Table columns={['Measure', 'Availability']} rows={[
        ['ar', 'Receivables turnover and DSO', 'Unavailable · comparable average historical receivable balances and credit sales coverage required'],
        ['inv', 'Inventory turnover and DIO', 'Unavailable · comparable average historical carrying values and complete COGS required'],
        ['ap', 'DPO and cash conversion cycle', 'Unavailable · payable balances and matched purchase costs required']
      ]} />
    </Panel>
  </>
}
