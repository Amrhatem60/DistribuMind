import { CartesianGrid, Legend, Line, LineChart, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts'
import { useI18n } from '../../i18n/LocaleProvider'

const currency = new Intl.NumberFormat('en-EG', { style: 'currency', currency: 'EGP' })
const number = new Intl.NumberFormat('en-EG', { maximumFractionDigits: 3 })
export const money = (value) => value == null ? 'Unavailable' : currency.format(value)
export const qty = (value) => value == null ? '—' : number.format(value)
export const pct = (value) => value == null ? 'Unavailable' : `${number.format(value)}%`
export const today = () => new Intl.DateTimeFormat('en-CA', { timeZone: 'Africa/Cairo', year: 'numeric', month: '2-digit', day: '2-digit' }).format(new Date())

export function useReportFormat() {
  const { t, number, money, percent, date, status, unit } = useI18n('analytics')
  const qty = value => value == null ? '—' : number(value,{maximumFractionDigits:3})
  return {
    t, money, qty, status: value => value == null ? t('Unavailable') : status(value),
    pct: value => value == null ? t('Unavailable') : percent(value / 100,{maximumFractionDigits:3}),
    count: value => value == null ? t('Unavailable') : qty(value),
    amount: (value, unitCode) => value == null ? t('Unavailable') : `${qty(value)} ${unit(unitCode)}`,
    formatDate: value => date(value,{dateStyle:'medium'}),
    formatTime: value => date(value,{hour:'numeric',minute:'2-digit'}),
  }
}

export function Panel({ title, detail, children }) {
  const { t } = useReportFormat()
  return <section className="bi-panel"><h2>{t(title)}</h2>{detail && <p>{t(detail)}</p>}{children}</section>
}

export function Metrics({ items }) {
  const { t } = useReportFormat()
  return <dl className="bi-metrics">{items.map(([label, value, note]) => <div key={label}>
    <dt>{t(label)}</dt><dd>{value}</dd>{note && <dd className="bi-note">{typeof note==='string'?t(note):note}</dd>}
  </div>)}</dl>
}

export function Table({ columns, rows, empty = 'No records match this selection.' }) {
  const { t } = useReportFormat()
  if (!rows.length) return <p className="bi-empty">{t(empty)}</p>
  return <div className="bi-scroll" tabIndex={0} role="region" aria-label={columns.map(column=>t(column)).join(', ')}><table>
    <thead><tr>{columns.map((column) => <th key={column} scope="col">{t(column)}</th>)}</tr></thead>
    <tbody>{rows.map(([id, ...cells]) => <tr key={id}>{cells.map((cell, index) => <td key={columns[index]}>{cell}</td>)}</tr>)}</tbody>
  </table></div>
}

const colors = ['var(--navy)', 'var(--steel)', '#84623b', '#72658d']
export function Trend({ rows, series, format = money, dateKey = 'date' }) {
  const display = useReportFormat()
  const formatter = format === money ? display.money : format === qty ? display.qty : format === pct ? display.pct : format
  const dateLabel = value => typeof value==='string' && /^\d{4}-\d{2}-\d{2}$/.test(value) ? display.formatDate(value) : value
  if (!rows.some((row) => series.some(([key]) => row[key] != null))) return <p className="bi-empty">{display.t('No chartable records for this selection.')}</p>
  return <div className="bi-chart"><ResponsiveContainer width="100%" height="100%" minWidth={0}>
    <LineChart data={rows} margin={{ top: 10, right: 16, bottom: 0, left: 10 }}>
      <CartesianGrid stroke="#e2e8f1" vertical={false} />
      <XAxis dataKey={dateKey} minTickGap={28} tickFormatter={dateLabel} tick={{fontSize:11}} />
      <YAxis width={79} tickFormatter={display.qty} tick={{fontSize:11}} />
      <Tooltip formatter={formatter} labelFormatter={dateLabel} />
      <Legend />
      {series.map(([key, label], i) => <Line key={key} dataKey={key} name={display.t(label)} stroke={colors[i%colors.length]} strokeWidth={2} strokeDasharray={i%2?'6 3':undefined} dot={rows.length < 8} isAnimationActive={false} />)}
    </LineChart>
  </ResponsiveContainer></div>
}
