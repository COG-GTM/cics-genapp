import { useState } from 'react';
import { Link } from 'react-router-dom';
import client from '../../api/client';
import './CustomerForm.css';

const emptyForm = {
  firstName: '',
  lastName: '',
  dateOfBirth: '',
  houseName: '',
  houseNumber: '',
  postcode: '',
  phoneHome: '',
  phoneMobile: '',
  emailAddress: '',
};

function CustomerAdd() {
  const [form, setForm] = useState({ ...emptyForm });
  const [message, setMessage] = useState('');
  const [messageType, setMessageType] = useState('');
  const [newCustomerNumber, setNewCustomerNumber] = useState(null);

  const handleChange = (e) => {
    const { name, value } = e.target;
    setForm((prev) => ({ ...prev, [name]: value }));
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    setMessage('');
    setMessageType('');
    setNewCustomerNumber(null);

    try {
      const response = await client.post('/customers', form);
      setNewCustomerNumber(response.data.customerNumber);
      setMessage(response.data.message);
      setMessageType('success');
      setForm({ ...emptyForm });
    } catch (err) {
      const errorMsg =
        err.response?.data?.error || 'Error Adding Customer';
      setMessage(errorMsg);
      setMessageType('error');
    }
  };

  return (
    <div className="customer-form-page">
      <h2>Customer Add</h2>

      <form onSubmit={handleSubmit} className="form-section">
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
          <button type="submit" className="btn btn-primary">Add Customer</button>
          <Link to="/customers" className="btn btn-secondary">Back to Menu</Link>
        </div>
      </form>

      {message && (
        <div className={`message message-${messageType}`}>
          {newCustomerNumber !== null && (
            <span className="customer-number-result">Customer Number: {newCustomerNumber}</span>
          )}
          <span>{message}</span>
        </div>
      )}
    </div>
  );
}

export default CustomerAdd;
