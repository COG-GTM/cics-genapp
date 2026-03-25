import { NavLink, Outlet } from 'react-router-dom';
import './Layout.css';

function Layout() {
  return (
    <div className="layout">
      <header className="header">
        <h1>General Insurance Application</h1>
      </header>
      <nav className="nav">
        <NavLink to="/customers" className={({ isActive }) => (isActive ? 'nav-link active' : 'nav-link')}>
          Customer Menu
        </NavLink>
        <span className="nav-link disabled" title="Coming soon">Motor Policies</span>
        <span className="nav-link disabled" title="Coming soon">Endowment Policies</span>
        <span className="nav-link disabled" title="Coming soon">House Policies</span>
        <span className="nav-link disabled" title="Coming soon">Commercial Policies</span>
        <span className="nav-link disabled" title="Coming soon">Claims</span>
      </nav>
      <main className="main">
        <Outlet />
      </main>
    </div>
  );
}

export default Layout;
