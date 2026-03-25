import { Link } from 'react-router-dom';
import './CustomerMenu.css';

function CustomerMenu() {
  return (
    <div className="customer-menu">
      <h2>General Insurance Customer Menu</h2>
      <div className="menu-options">
        <Link to="/customers/inquiry" className="menu-option">
          <span className="option-number">1</span>
          <span className="option-label">Customer Inquiry</span>
        </Link>
        <Link to="/customers/add" className="menu-option">
          <span className="option-number">2</span>
          <span className="option-label">Customer Add</span>
        </Link>
        <Link to="/customers/update" className="menu-option">
          <span className="option-number">4</span>
          <span className="option-label">Customer Update</span>
        </Link>
      </div>
      <div className="status-area" id="statusMessage"></div>
    </div>
  );
}

export default CustomerMenu;
