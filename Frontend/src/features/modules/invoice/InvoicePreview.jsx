import { useEffect, useState } from 'react'
import { Download, ExternalLink } from 'lucide-react'
import { apiRequest } from '../../../services/api'
import { hasArabic, invoiceDefinition } from './invoiceDefinition'
import { prepareArabicDocumentText } from './arabicDocumentText'
import { useI18n } from '../../../i18n/LocaleProvider'
import amiri from './fonts/Amiri-Regular.ttf?url'

async function readFont(signal) {
  const response = await fetch(amiri, { signal })
  if (!response.ok) throw new Error('Unable to load the invoice font.')
  const buffer = await response.blob()
  return await new Promise((resolve, reject) => {
    const reader = new FileReader()
    reader.onload = () => resolve(reader.result.split(',')[1])
    reader.onerror = () => reject(new Error('Unable to read the invoice font.'))
    reader.readAsDataURL(buffer)
  })
}

async function makePdf(document, signal, locale) {
  const [{ default: pdfmake }, { default: fonts }] = await Promise.all([
    import('pdfmake/build/pdfmake'), import('pdfmake/build/vfs_fonts'),
  ])
  const fontMap = {
    Roboto: { normal: 'Roboto-Regular.ttf', bold: 'Roboto-Medium.ttf', italics: 'Roboto-Italic.ttf', bolditalics: 'Roboto-MediumItalic.ttf' },
  }
  const virtualFiles = { ...fonts }
  let arabic
  if (locale==='ar-EG'||hasArabic(JSON.stringify(document.snapshot))) {
    const filename = 'Amiri-Regular.ttf'
    virtualFiles[filename] = await readFont(signal)
    fontMap.Amiri = { normal: filename, bold: filename, italics: filename, bolditalics: filename }
    arabic=await prepareArabicDocumentText(amiri)
  }
  const definition=invoiceDefinition(document,locale,arabic?.render)
  try{return await new Promise((resolve, reject) => {
    const timeout = setTimeout(() => reject(new Error('The PDF could not be rendered. Try again or download from a supported browser.')), 20000)
    try {
      pdfmake.createPdf(definition, {}, fontMap, virtualFiles).getBlob(blob => {
        clearTimeout(timeout)
        resolve(blob)
      })
    } catch (error) {
      clearTimeout(timeout)
      reject(error)
    }
  })}finally{arabic?.dispose()}
}

export function InvoicePreview({ invoiceId }) {
  const {t,locale,error:localError}=useI18n('invoice')
  const [documentLanguage,setDocumentLanguage]=useState(null)
  const language=documentLanguage??locale
  const [state, setState] = useState(null)
  const [attempt, setAttempt] = useState(0)

  useEffect(() => {
    const controller = new AbortController()
    let url
    async function load() {
      setState(null)
      try {
        const document = await apiRequest(`/invoices/${invoiceId}/document`, { signal: controller.signal })
        if (controller.signal.aborted) return
        const blob = await makePdf(document, controller.signal,language)
        if (controller.signal.aborted) return
        url = URL.createObjectURL(blob)
        setState({ url, filename: document.snapshot.number.replace(/[^a-zA-Z0-9._-]/g, '-') + (language==='ar-EG'?'-ar':'') + '.pdf' })
      } catch (error) {
        if (!controller.signal.aborted) setState({ error: error.message || 'Unable to render the invoice.' })
      }
    }
    load()
    return () => {
      controller.abort()
      if (url) URL.revokeObjectURL(url)
    }
  }, [invoiceId, attempt, language])

  return <section className="invoice-preview" aria-label={t('Printable invoice preview')}>
    <label>{t('Document language')} <select value={language} onChange={event=>setDocumentLanguage(event.target.value)}><option value="en" lang="en">English</option><option value="ar-EG" lang="ar-EG">العربية</option></select></label>
    {!state && <p role="status">{t('Preparing A4 preview…')}</p>}
    {state?.error && <div className="module-error" role="alert">
      <p>{localError(state.error)}</p><button type="button" className="secondary-button" onClick={() => setAttempt(current => current + 1)}>{t('Retry')}</button>
    </div>}
    {state?.url && <>
      <div className="invoice-actions">
        <a className="primary-button" href={state.url} download={state.filename}><Download size={16} aria-hidden="true" />{t('Download PDF')}</a>
        <a className="secondary-button" href={state.url} target="_blank" rel="noopener"><ExternalLink size={16} aria-hidden="true" />{t('Open PDF to print')}</a>
      </div>
      <p>{t('Print the PDF at actual size on A4. The PDF opens separately if your browser cannot display the embedded preview.')}</p>
      <iframe title={t('A4 sales invoice PDF')} src={state.url} />
    </>}
  </section>
}
