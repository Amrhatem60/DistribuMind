import { useEffect } from 'react'
import { Navigate, Route, Routes, useLocation, useNavigate, useOutletContext } from 'react-router-dom'
import { AccountForm, Welcome } from '../features/auth/PublicPages'
import AssistantPage from '../features/assistant/AssistantPage'
import Dashboard from '../features/dashboard/Dashboard'
import { homeForRoles, Shell } from './Shell'
import { ModulePage } from '../features/modules/ModulePage'
import { InventoryPage } from '../features/modules/InventoryPage'
import { PricingPage } from '../features/modules/PricingPage'
import { SalesOrdersPage } from '../features/modules/SalesOrdersPage'
import { BillingPage } from '../features/modules/BillingPage'
import { ProfitabilityPage } from '../features/modules/ProfitabilityPage'
import { DeliveryPlansPage } from '../features/modules/DeliveryPlansPage'
import { ReturnsPage } from '../features/modules/ReturnsPage'
import { ScenariosPage } from '../features/modules/ScenariosPage'
import { isLoggedIn } from '../services/auth'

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
  return path === '/' ? <Dashboard /> : <Navigate to={path} replace />
}

export default function App() {
  const navigate = useNavigate()
  const location = useLocation()
  useEffect(() => {
    const onExpired = () => navigate('/login', { replace: true })
    window.addEventListener('distribumind:session-expired', onExpired)
    return () => window.removeEventListener('distribumind:session-expired', onExpired)
  }, [navigate])

  return <Routes>
    <Route path="/welcome" element={isLoggedIn() ? <Navigate to="/" replace /> : <Welcome />} />
    <Route path="/login" element={isLoggedIn() ? <Navigate to="/" replace /> : <AccountForm key="login" />} />
    <Route path="/register" element={isLoggedIn() ? <Navigate to="/" replace /> : <AccountForm key="register" creating />} />
    <Route path="/" element={isLoggedIn() ? <Shell /> : location.pathname === '/' ? <Welcome/> : <Navigate to="/login" replace />}>
      <Route index element={<Home />} />
      <Route path="assistant" element={<AssistantPage/>} />
      <Route path="inventory" element={<InventoryPage />} />
      <Route path="products/units" element={<ModulePage key="units" moduleKey="units" title="Units" />} />
      <Route path="price-lists" element={<PricingPage />} />
      <Route path="sales-orders" element={<SalesOrdersPage key="sales-orders" />} />
      <Route path="fulfilment" element={<SalesOrdersPage key="fulfilment" fulfilmentMode />} />
      <Route path="invoices" element={<BillingPage key="invoices" mode="invoices" />} />
      <Route path="payments" element={<BillingPage key="payments" mode="payments" />} />
      <Route path="profitability" element={<ProfitabilityPage />} />
      <Route path="deliveries" element={<DeliveryPlansPage />} />
      <Route path="returns" element={<ReturnsPage />} />
      <Route path="what-if" element={<ScenariosPage />} />
      {modules.map(([path,title]) => <Route key={path} path={path} element={<ModulePage key={path} moduleKey={path} title={title} />} />)}
      <Route path="*" element={<Navigate to="/" replace />} />
    </Route>
  </Routes>
}
