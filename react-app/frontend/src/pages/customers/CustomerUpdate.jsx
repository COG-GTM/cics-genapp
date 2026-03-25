import { useState } from 'react';
import { Link } from 'react-router-dom';
import client from '../../api/client';
import './CustomerForm.css';

function CustomerUpdate() {
  const [customerNumber, setCustomerNumber] = useState('');
  const [form, setForm] = useState(null);
  const [message, setMessage] = useState('');
  const [messageType, setMessageType] = useState('');

  const handleLookup = async (e) => {
    e.preventDefault();
    setMessage('');
    setMessageType('');
    setForm(null);

    const paddedNumber = customerNumber.padStart(10, '0');

    try {
      const response = await client.get(`/customers/${paddedNumber}`);
      setForm({ ...response.data });
    } catch (err) {
      const errorMsg =
        err.response?.data?.error || 'No data was returned.';
      setMessage(errorMsg);
      setMessageType('error');
    }
  };

  const handleChange = (e) => {
    const { name, value } = e.target;
    setForm((prev) => ({ ...prev, [name]: value }));
  };

  const handleUpdate = async (e) => {
    e.preventDefault();
    setMessage('');
    setMessageType('');

    try {
      const response = await client.put(`/customers/${form.customerNumber}`, form);
      setMessage(response.data.message);
      setMessageType('success');
    } catch (err) {
      const errorMsg =
        err.response?.data?.error || 'Error Updating Customer';
      setMessage(errorMsg);
      setMessageType('error');
    }
  };

  return (
    <div className="customer-form-page">
      <h2>Customer Update</h2>

      <form onSubmit={handleLookup} className="form-section">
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
          <button type="submit" className="btn btn-primary">Look Up</button>
          <Link to="/customers" className="btn btn-secondary">Back to Menu</Link>
        </div>
      </form>

      {message && (
        <div className={`message message-${messageType}`}>{message}</div>
      )}

      {form && (
        <form onSubmit={handleUpdate} className="form-section">
          <h3>Edit Customer Details</h3>
          <div className="form-row">
            <label>Customer Number</label>
            <span className="readonly-value">{form.customerNumber}</span>
          </div>
          <div className="form-row">
            <label htmlFor="firstName">First Name</label>
            <input id="firstName" name="firstName" type="text" maxLength={10} value={form.firstName} onChange={handleChange} className="input-field" />
          </div>
          <div className="form-row">
            <label htmlFor="lastName">Last Name</label>
            <input id="lastName" name="lastName" type="text" maxLength={20} value={form.lastName} onChange={handleChange} className="input-field" />
          </div>
          <div className="form-row">
            <label htmlFor="dateOfBirth">Date of Birth</label>
            <input id="dateOfBirth" name="dateOfBirth" type="text" maxLength={10} value={form.dateOfBirth} onChange={handleChange} placeholder="yyyy-mm-dd" className="input-field" />
          </div>
          <div className="form-row">
            <label htmlFor="houseName">House Name</label>
            <input id="houseName" name="houseName" type="text" maxLength={20} value={form.houseName} onChange={handleChange} className="input-field" />
          </div>
          <div className="form-row">
            <label htmlFor="houseNumber">House Number</label>
            <input id="houseNumber" name="houseNumber" type="text" maxLength={4} value={form.houseNumber} onChange={handleChange} className="input-field input-short" />
          </div>
          <div className="form-row">
            <label htmlFor="postcode">Postcode</label>
            <input id="postcode" name="postcode" type="text" maxLength={8} value={form.postcode} onChange={handleChange} className="input-field input-medium" />
          </div>
          <div className="form-row">
            <label htmlFor="phoneHome">Phone Home</label>
            <input id="phoneHome" name="phoneHome" type="text" maxLength={20} value={form.phoneHome} onChange={handleChange} className="input-field" />
          </div>
          <div className="form-row">
            <label htmlFor="phoneMobile">Phone Mobile</label>
            <input id="phoneMobile" name="phoneMobile" type="text" maxLength={20} value={form.phoneMobile} onChange={handleChange} className="input-field" />
          </div>
          <div className="form-row">
            <label htmlFor="emailAddress">Email Address</label>
            <input id="emailAddress" name="emailAddress" type="text" maxLength={100} value={form.emailAddress} onChange={handleChange} className="input-field input-wide" />
          </div>
          <div className="form-actions">
            <button type="submit" className="btn btn-primary">Update Customer</button>
            <Link to="/customers" className="btn btn-secondary">Back to Menu</Link>
          </div>
        </form>
      )}
    </div>
  );
}

export default CustomerUpdate;
