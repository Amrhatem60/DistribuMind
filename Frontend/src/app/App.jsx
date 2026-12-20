import {useI18n} from '../i18n/LocaleProvider'
import { useEffect } from 'react'
import { lazy, Suspense } from 'react'
import { Navigate, Route, Routes, useLocation, useNavigate, useOutletContext } from 'react-router-dom'
import { Welcome } from '../features/auth/PublicPages'
import { AuthEntry } from '../features/auth/Passwordless'
import { homeForRoles, Shell } from './Shell'
import { ModulePage } from '../features/modules/ModulePage'
import { InventoryPage } from '../features/modules/InventoryPage'
import { ProductDetails, StockHealthPage } from '../features/modules/StockHealthPage'
import { PricingPage } from '../features/modules/PricingPage'
import { SalesOrdersPage } from '../features/modules/SalesOrdersPage'
import { BillingPage } from '../features/modules/BillingPage'
import { ProfitabilityPage } from '../features/modules/ProfitabilityPage'
import { DeliveryPlansPage } from '../features/modules/DeliveryPlansPage'
import { ReturnsPage } from '../features/modules/ReturnsPage'
import { ScenariosPage } from '../features/modules/ScenariosPage'
import { OptimizationPage } from '../features/optimization/OptimizationPage'
import { DecisionCenter } from '../features/optimization/DecisionCenter'
import { NotificationManagement, NotificationsPage } from '../features/notifications/NotificationsPage'
import { isLoggedIn } from '../services/auth'
import { LocalizedStatus } from '../i18n/LocaleProvider'

const IntelligencePage = lazy(() => import('../features/intelligence/IntelligencePage'))
const AssistantPage = lazy(() => import('../features/assistant/AssistantPage'))
const Dashboard = lazy(() => import('../features/dashboard/Dashboard'))

function DashboardEntry() {
  return <Suspense fallback={<LocalizedStatus label="Loading dashboard…"/>}><Dashboard /></Suspense>
}

const modules = [
  ['products','Products'],['categories','Categories'],['suppliers','Suppliers'],['customers','Customers'],
  ['warehouses','Warehouses'],['purchase-orders','Purchase Orders'],['goods-receipts','Goods Receipts'],
  ['vehicles','Vehicles'],
  ['demand-planning','Demand Planning'],
  ['users','Users'],['roles','Roles'],['audit-log','Audit Log']
]

function Home() {
  const user = useOutletContext()
  const path = homeForRoles(user?.roles)
  return path === '/' ? <DashboardEntry /> : <Navigate to={path} replace />
}

export default function App() {
  const {t:localizeUi}=useI18n('biSuite')
  const navigate = useNavigate()
  const location = useLocation()
  useEffect(() => {
    const onExpired = () => navigate('/login', { replace: true })
    window.addEventListener('distribumind:session-expired', onExpired)
    return () => window.removeEventListener('distribumind:session-expired', onExpired)
  }, [navigate])

  return <Routes>
    <Route path="/welcome" element={isLoggedIn() ? <Navigate to="/" replace /> : <Welcome />} />
    <Route path="/login" element={isLoggedIn() ? <Navigate to="/" replace /> : <AuthEntry key="login" />} />
    <Route path="/register" element={isLoggedIn() ? <Navigate to="/" replace /> : <AuthEntry key="register" registering />} />
    <Route path="/" element={isLoggedIn() ? <Shell /> : location.pathname === '/' ? <Welcome/> : <Navigate to="/login" replace />}>
      <Route index element={<Home />} />
      <Route path="dashboard" element={<DashboardEntry />} />
      <Route path="assistant" element={<Suspense fallback={<LocalizedStatus label="Loading assistant…"/>}><AssistantPage /></Suspense>} />
      <Route path="inventory" element={<InventoryPage />} />
      <Route path="inventory/stock-health" element={<StockHealthPage />} />
      <Route path="products/units" element={<ModulePage key="units" moduleKey="units" title={localizeUi("Units")} />} />
      <Route path="products/:id" element={<ProductDetails />} />
      <Route path="price-lists" element={<PricingPage />} />
      <Route path="sales-orders" element={<SalesOrdersPage key="sales-orders" />} />
      <Route path="fulfilment" element={<SalesOrdersPage key="fulfilment" fulfilmentMode />} />
      <Route path="invoices" element={<BillingPage key="invoices" mode="invoices" />} />
      <Route path="payments" element={<BillingPage key="payments" mode="payments" />} />
      <Route path="profitability" element={<ProfitabilityPage />} />
      <Route path="analytics/intelligence" element={<Suspense fallback={<LocalizedStatus label="Loading business intelligence…"/>}><IntelligencePage /></Suspense>} />
      <Route path="deliveries" element={<DeliveryPlansPage />} />
      <Route path="returns" element={<ReturnsPage />} />
      <Route path="what-if" element={<ScenariosPage />} />
      <Route path="decision-center" element={<DecisionCenter />} />
      <Route path="operations-research" element={<OptimizationPage />} />
      <Route path="notifications" element={<NotificationsPage />} />
      <Route path="notification-management" element={<NotificationManagement />} />
      {modules.map(([path,title]) => <Route key={path} path={path} element={<ModulePage key={path} moduleKey={path} title={title} />} />)}
      <Route path="*" element={<Navigate to="/" replace />} />
    </Route>
  </Routes>
}
