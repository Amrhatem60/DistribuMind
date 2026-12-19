import assert from 'node:assert/strict'
import test from 'node:test'
import { decimalText, invoiceDefinition } from './invoiceDefinition.js'

test('decimal values render at stored precision without conversion to binary numbers', () => {
  assert.equal(decimalText('999999999999999.2300', 2), '999,999,999,999,999.23')
  assert.equal(decimalText('0.010', 2), '0.01')
  assert.equal(decimalText('2.375'), '2.375')
  assert.equal(decimalText(null, 2), '—')
})

const snapshot = {
  number: 'INV-TEST', currency: 'EGP', legacy: false, issuer: null, termsDays: 15,
  issueDate: '2026-12-13', dueDate: '2026-12-28', customer: { id: 'customer-test' },
  lines: [{ productId: 'product-test', quantity: '2.375', unitPrice: '12.00', discount: '1.50', total: '27.00' }],
  subtotal: '28.50', discountTotal: '1.50', total: '27.00', lineAmountsReconcile: true,
}

test('provides an A4 PDF definition with repeatable headers and the authoritative net and document amounts', () => {
  const definition = invoiceDefinition({ snapshot, status: 'UNPAID' })
  const table = definition.content.find(block => block.table).table
  assert.equal(definition.pageSize, 'A4')
  assert.equal(table.headerRows, 1)
  assert.equal(table.body[1][1].text, '2.375')
  assert.equal(table.body[1][4].text, '1.50')
  assert.equal(table.body[1][5].text, '27.00')
  assert.equal(definition.content.at(-1).columns[1].table.body.at(-1)[1].text, 'EGP 27.00')
})

test('historical inconsistencies preserve the recorded total and withhold unsupported subtotals', () => {
  const definition = invoiceDefinition({
    snapshot: { ...snapshot, legacy: true, lineAmountsReconcile: false, total: '31.00' }, status: 'VOID',
  })
  const totals = definition.content.at(-1).columns[1].table.body
  assert.equal(totals.length, 1)
  assert.equal(totals[0][1].text, 'EGP 31.00')
  assert(definition.content.some(block => block.text?.includes('cannot be reconciled')))
})

test('Arabic presentation mirrors line columns and preserves immutable financial snapshot and current settlement', () => {
  const original=structuredClone(snapshot)
  const definition=invoiceDefinition({snapshot,status:'PARTIALLY_PAID',settlement:{allocated:10,approvedCredits:2,outstanding:15,asOf:'2026-12-18'}},'ar-EG')
  const table=definition.content.find(block=>block.table).table
  assert.equal(table.headerRows,1)
  assert.equal(table.body[1][0].text,'27.00')
  assert.equal(table.body[1][1].text,'1.50')
  assert.equal(table.body[1][4].text,'2.375')
  assert.equal(table.body[0][0].text,'صافي المبلغ')
  assert.equal(definition.content.at(-1).stack[1].table.body.at(-1)[0].text,'EGP 15.00')
  assert.deepEqual(snapshot,original)
})
