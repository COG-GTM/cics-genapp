const express = require('express');
const router = express.Router();
const db = require('../db');

// GET /api/customers - List all customers
router.get('/', (req, res) => {
  try {
    const customers = db.prepare('SELECT * FROM customers ORDER BY customerNumber').all();
    res.json(customers);
  } catch (err) {
    res.status(500).json({ error: 'Error retrieving customers' });
  }
});

// GET /api/customers/:id - Inquiry (mirrors option 1 / LGICUS01 -> LGICDB01)
router.get('/:id', (req, res) => {
  try {
    const customer = db
      .prepare('SELECT * FROM customers WHERE customerNumber = ?')
      .get(req.params.id);

    if (!customer) {
      return res.status(404).json({ error: 'No data was returned.' });
    }

    res.json(customer);
  } catch (err) {
    res.status(500).json({ error: 'Error retrieving customer' });
  }
});

// POST /api/customers - Add (mirrors option 2 / LGACUS01 -> LGACDB01)
router.post('/', (req, res) => {
  try {
    const {
      firstName,
      lastName,
      dateOfBirth,
      houseName,
      houseNumber,
      postcode,
      phoneHome,
      phoneMobile,
      emailAddress,
    } = req.body;

    // Uppercase the postcode before insert (mirrors UPPER-CASE(CA-POSTCODE))
    const upperPostcode = postcode ? postcode.toUpperCase() : '';

    const result = db
      .prepare(
        `INSERT INTO customers (firstName, lastName, dateOfBirth, houseName, houseNumber, postcode, phoneMobile, phoneHome, emailAddress)
         VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)`
      )
      .run(
        firstName || '',
        lastName || '',
        dateOfBirth || '',
        houseName || '',
        houseNumber || '',
        upperPostcode,
        phoneMobile || '',
        phoneHome || '',
        emailAddress || ''
      );

    res.status(201).json({
      customerNumber: result.lastInsertRowid,
      message: 'New Customer Inserted',
    });
  } catch (err) {
    res.status(500).json({ error: 'Error Adding Customer' });
  }
});

// PUT /api/customers/:id - Update (mirrors option 4 / LGUCUS01 -> LGUCDB01)
router.put('/:id', (req, res) => {
  try {
    const {
      firstName,
      lastName,
      dateOfBirth,
      houseName,
      houseNumber,
      postcode,
      phoneHome,
      phoneMobile,
      emailAddress,
    } = req.body;

    // Uppercase the postcode before update (mirrors UPPER-CASE(CA-POSTCODE))
    const upperPostcode = postcode ? postcode.toUpperCase() : '';

    const result = db
      .prepare(
        `UPDATE customers
         SET firstName = ?, lastName = ?, dateOfBirth = ?, houseName = ?, houseNumber = ?,
             postcode = ?, phoneMobile = ?, phoneHome = ?, emailAddress = ?
         WHERE customerNumber = ?`
      )
      .run(
        firstName || '',
        lastName || '',
        dateOfBirth || '',
        houseName || '',
        houseNumber || '',
        upperPostcode,
        phoneMobile || '',
        phoneHome || '',
        emailAddress || '',
        req.params.id
      );

    if (result.changes === 0) {
      return res.status(404).json({ error: 'No data was returned.' });
    }

    res.json({
      customerNumber: Number(req.params.id),
      message: 'Customer details updated',
    });
  } catch (err) {
    res.status(500).json({ error: 'Error Updating Customer' });
  }
});

module.exports = router;
