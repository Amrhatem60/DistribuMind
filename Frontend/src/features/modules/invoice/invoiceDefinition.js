import {translate, statusLabel, formatDate, unitLabel} from '../../../i18n/locale.js'

const navy = '#142B49'
const steel = '#315D87'
const muted = '#52647B'
const paper = '#FFFFFF'
const date = new Intl.DateTimeFormat('en-GB', { day: 'numeric', month: 'short', year: 'numeric', timeZone: 'UTC' })
export const hasArabic = value => /\p{Script=Arabic}/u.test(value)

export function decimalText(value, minimumFractionDigits = 0) {
  if (value == null) return '—'
  const [whole, fraction = ''] = String(value).split('.')
  const decimals = fraction.replace(/0+$/, '').padEnd(minimumFractionDigits, '0')
  const formatted = whole.replace(/\B(?=(\d{3})+(?!\d))/g, ',')
  return decimals ? `${formatted}.${decimals}` : formatted
}

function currency(value) {
  return value == null ? '—' : `EGP ${decimalText(value, 2)}`
}

function numberCell(value, fraction = 0) {
  return { text: decimalText(value, fraction), alignment: 'right', noWrap: true }
}

export function invoiceDefinition({ snapshot, status, settlement }, locale='en', renderArabic) {
  const rtl=locale==='ar-EG'
  const t=(key,params)=>translate(locale,'invoice',key,params)
  const mirror=values=>rtl?[...values].reverse():values
  const calendarDate=value=>value?(rtl?formatDate(locale,value,{day:'numeric',month:'short',year:'numeric'}):date.format(new Date(`${value}T00:00:00Z`))):'—'
  const sizes={issuer:16,heading:27,number:11,status:9,voidStatus:9,label:8,muted:8,description:9,tableHeader:8.5,amount:10,finalTotal:13}
  function text(value,props={},width=170){
    const content=String(value??'—')
    const alignment=props.alignment??(rtl?'right':undefined)
    if(hasArabic(content)&&renderArabic){
      return {...props,...renderArabic(content,{width,fontSize:sizes[props.style]??10,bold:props.bold||['issuer','heading','number','status','label','tableHeader','finalTotal'].includes(props.style),color:['muted','description'].includes(props.style)?muted:props.style==='voidStatus'?'#9D2727':navy,alignment:alignment??'left'}),alignment}
    }
    return {text:content,...(hasArabic(content)?{font:'Amiri'}:{}),...props,alignment}
  }
  function info(label,value,width){return {stack:[text(t(label),{style:'label'},width),text(value||'—',{},width)],margin:[0,0,0,7]}}
  function itemLabel(line){return {stack:[text(line.name||t('Historical product'),{bold:true},160),text(line.sku||line.productId||t('No item reference'),{style:'muted'},160),...(line.description?[text(line.description,{style:'description'},160)]:[])]}}
  function totalRow(label,amount,final=false){const style=final?'finalTotal':'amount';return mirror([text(t(label),{style},142),{text:currency(amount),style,alignment:'right',noWrap:true}])}
  const { customer, issuer, lines, number, legacy, lineAmountsReconcile } = snapshot
  const columns = ['Product / description', 'Qty', 'Unit', 'Unit price', 'Discount', 'Net amount']
  const firstPage = [
    {
      columns: mirror([
        { width: '*', stack: [
          ...(issuer?.logoData ? [{ image: issuer.logoData, fit: [160, 45], margin: [0, 0, 0, 10] }] : []),
          text(issuer?.name || t('Issuer details unavailable'),{style:'issuer'},200),
          ...(issuer?.address ? [text(issuer.address,{style:'description'},200)] : []),
        ] },
        { width: rtl?190:'auto', alignment: rtl?'left':'right', stack: [
          text(t('Sales invoice'),{style:'heading',alignment:rtl?'left':'right'},190),
          { text: number, style: 'number' },
          text(rtl?statusLabel(locale,status):status.replaceAll('_',' '),{style:status==='VOID'?'voidStatus':'status',alignment:rtl?'left':'right'},190),
        ] },
      ]),
      columnGap: 22,
      margin: [0, 0, 0, 20],
    },
    {
      columns: mirror([
        { width: '*', stack: [
          text(t('BILL TO'),{style:'label'},200),
          text(customer.name || t('Historical customer details unavailable'),{bold:true},200),
          text(customer.code || customer.id,{style:'description'},200),
          ...(customer.address ? [text(customer.address,{style:'description'},200)] : []),
        ] },
        { width: 119, stack: [info('ISSUE DATE', calendarDate(snapshot.issueDate),119),
          info('DUE DATE', calendarDate(snapshot.dueDate),119)] },
        { width: 98, stack: [info('PAYMENT TERMS', snapshot.termsDays == null ? null
          : snapshot.termsDays === 0 ? t('Due on issue') : t('{count} days',{count:snapshot.termsDays}),98), info('CURRENCY', snapshot.currency,98)] },
      ]),
      columnGap: 15,
      margin: [0, 0, 0, 13],
    },
  ]
  const rows = lines.map(line => mirror([
    itemLabel(line), numberCell(line.quantity), text(unitLabel(locale,line.unit) || '—',{},rtl?35:33), numberCell(line.unitPrice, 2),
    numberCell(line.discount, 2), numberCell(line.total, 2),
  ]))
  const totals = [
    ...(lineAmountsReconcile ? [totalRow('Subtotal before discounts', snapshot.subtotal),
      totalRow('Discounts', snapshot.discountTotal)] : []),
    totalRow('Invoice total', snapshot.total, true),
  ]
  return {
    pageSize: 'A4',
    pageMargins: [35, 35, 35, 49],
    info: { title: `Sales invoice ${number}`, ...(issuer?.name ? { author: issuer.name } : {}) },
    defaultStyle: { font: 'Roboto', fontSize: 10, color: navy, lineHeight: 1.1 },
    styles: {
      issuer: { fontSize: 16, bold: true },
      heading: { fontSize: 27, bold: true, color: navy },
      number: { fontSize: 11, bold: true, color: steel, margin: [0, 4, 0, 4] },
      status: { fontSize: 9, bold: true, color: steel },
      voidStatus: { fontSize: 9, bold: true, color: '#9D2727' },
      label: { fontSize: 8, bold: true, color: steel, margin: [0, 0, 0, 3] },
      muted: { fontSize: 8, color: muted },
      description: { fontSize: 9, color: muted, margin: [0, 3, 0, 0] },
      tableHeader: { fontSize: 8.5, bold: true, color: navy, fillColor: '#EAF0F6' },
      amount: { fontSize: 10 },
      finalTotal: { fontSize: 13, color: navy, bold: true, fillColor: '#EAF0F6' },
    },
    footer: (current, count) => ({
      columns: mirror([{ text: number }, text(t('Page {page} of {total}',{page:current,total:count}),{alignment:rtl?'left':'right'},120)]),
      margin: [35, 11, 35, 0], color: muted, fontSize: 8,
    }),
    content: [
      ...firstPage,
      ...(legacy ? [text(t('Historical invoice. Issuer branding and descriptive master data were unavailable at migration.'),{style:'muted',margin:[0,0,0,10]},480)] : []),
      ...(rows.length ? [{
        table: { headerRows: 1, widths: rtl?mirror(['*',40,35,65,52,78]):['*','auto',33,'auto','auto','auto'], dontBreakRows: true,
          body: [mirror(columns.map((label,index)=>text(t(label),{style:'tableHeader',alignment:rtl?'right':[1,3,4,5].includes(index)?'right':'left'},[160,40,35,65,52,78][index]))), ...rows] },
        layout: {
          hLineWidth: () => 0.45, hLineColor: () => '#DAE4EE', vLineWidth: () => 0,
          paddingTop: () => 7, paddingBottom: () => 7, paddingLeft: () => 6, paddingRight: () => 6,
          fillColor: index => index > 0 && index % 2 === 0 ? '#F8FAFC' : paper,
        },
      }] : [text(t('No historical line items are available.'),{style:'muted'},480)]),
      ...(!lineAmountsReconcile ? [text(t('Recorded invoice total shown. The preserved lines cannot be reconciled to this total.'),{style:'muted',margin:[0,8,0,0]},480)] : []),
      {
        unbreakable: true,
        margin: [0, 15, 0, 0],
        columns: mirror([{ width: '*', text: '' }, {
          width: 'auto', layout: 'noBorders',
          table: { widths:mirror([142,'auto']), body: totals },
        }]),
      },
      ...(settlement?[{unbreakable:true,margin:[0,14,0,0],stack:[text(t('Current settlement as of {date}',{date:calendarDate(settlement.asOf)}),{style:'label'},300),{table:{widths:mirror([142,'auto']),body:[totalRow('Allocated payments',settlement.allocated),totalRow('Applied credit notes',settlement.approvedCredits),totalRow('Outstanding balance',settlement.outstanding,true)]},layout:'noBorders'}]}]:[]),
    ],
  }
}
