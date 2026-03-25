import { useState } from 'react';
import { Link } from 'react-router-dom';
import client from '../../api/client';
import './CustomerForm.css';

function CustomerInquiry() {
  const [customerNumber, setCustomerNumber] = useState('');
  const [customer, setCustomer] = useState(null);
  const [message, setMessage] = useState('');
  const [messageType, setMessageType] = useState('');

  const handleInquiry = async (e) => {
    e.preventDefault();
    setMessage('');
    setMessageType('');
    setCustomer(null);

    const paddedNumber = customerNumber.padStart(10, '0');

    try {
      const response = await client.get(`/customers/${paddedNumber}`);
      setCustomer(response.data);
    } catch (err) {
      const errorMsg =
        err.response?.data?.error || 'No data was returned.';
      setMessage(errorMsg);
      setMessageType('error');
    }
  };

  return (
    <div className="customer-form-page">
      <h2>Customer Inquiry</h2>

      <form onSubmit={handleInquiry} className="form-section">
        <div className="form-row">
          <label htmlFor="customerNumber">Customer Number</label>
          <input
            id="customerNumber"
            type="text"
            maxLength={10}
            value={customerNumber}
            onChange={(e) => setCustomerNumber(e.target.value.replace(/\D/g, ''))}
            placeholder="0000000001"
            className="input-field input-customer-number"
          />
        </div>
        <div className="form-actions">
          <button type="submit" className="btn btn-primary">Inquire</button>
          <Link to="/customers" className="btn btn-secondary">Back to Menu</Link>
        </div>
      </form>

      {message && (
        <div className={`message message-${messageType}`}>{message}</div>
      )}

      {customer && (
        <div className="form-section readonly-section">
          <h3>Customer Details</h3>
          <div className="form-row">
            <label>Customer Number</label>
            <span className="readonly-value">{customer.customerNumber}</span>
          </div>
          <div className="form-row">
            <label>First Name</label>
            <span className="readonly-value">{customer.firstName}</span>
          </div>
          <div className="form-row">
            <label>Last Name</label>
            <span className="readonly-value">{customer.lastName}</span>
          </div>
          <div className="form-row">
            <label>Date of Birth</label>
            <span className="readonly-value">{customer.dateOfBirth}</span>
          </div>
          <div className="form-row">
            <label>House Name</label>
            <span className="readonly-value">{customer.houseName}</span>
          </div>
          <div className="form-row">
            <label>House Number</label>
            <span className="readonly-value">{customer.houseNumber}</span>
          </div>
          <div className="form-row">
            <label>Postcode</label>
            <span className="readonly-value">{customer.postcode}</span>
          </div>
          <div className="form-row">
            <label>Phone Home</label>
            <span className="readonly-value">{customer.phoneHome}</span>
          </div>
          <div className="form-row">
            <label>Phone Mobile</label>
            <span className="readonly-value">{customer.phoneMobile}</span>
          </div>
          <div className="form-row">
            <label>Email Address</label>
            <span className="readonly-value">{customer.emailAddress}</span>
          </div>
        </div>
      )}
    </div>
  );
}

export default CustomerInquiry;
