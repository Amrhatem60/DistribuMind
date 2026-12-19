import React from 'react'
import ReactDOM from 'react-dom/client'
import { BrowserRouter } from 'react-router-dom'
import App from './app/App'
import { LocaleProvider } from './i18n/LocaleProvider'
import './i18n/locale.css'
import './styles.css'
import './workspace.css'
import './corporate.css'

ReactDOM.createRoot(document.getElementById('root')).render(
  <React.StrictMode><BrowserRouter><LocaleProvider><App /></LocaleProvider></BrowserRouter></React.StrictMode>
)
