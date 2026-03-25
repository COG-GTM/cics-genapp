import { BrowserRouter, Routes, Route, Navigate } from 'react-router-dom';
import Layout from './components/Layout';
import CustomerMenu from './pages/customers/CustomerMenu';
import CustomerInquiry from './pages/customers/CustomerInquiry';
import CustomerAdd from './pages/customers/CustomerAdd';
import CustomerUpdate from './pages/customers/CustomerUpdate';

function App() {
  return (
    <BrowserRouter>
      <Routes>
        <Route element={<Layout />}>
          <Route path="/" element={<Navigate to="/customers" replace />} />
          <Route path="/customers" element={<CustomerMenu />} />
          <Route path="/customers/inquiry" element={<CustomerInquiry />} />
          <Route path="/customers/add" element={<CustomerAdd />} />
          <Route path="/customers/update" element={<CustomerUpdate />} />
        </Route>
      </Routes>
    </BrowserRouter>
  );
}

export default App;
