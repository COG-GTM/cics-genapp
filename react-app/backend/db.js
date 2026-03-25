const Database = require('better-sqlite3');
const path = require('path');

const db = new Database(path.join(__dirname, 'genapp.db'));

db.pragma('journal_mode = WAL');

db.exec(`
  CREATE TABLE IF NOT EXISTS customers (
    customerNumber INTEGER PRIMARY KEY AUTOINCREMENT,
    firstName      TEXT NOT NULL DEFAULT '',
    lastName       TEXT NOT NULL DEFAULT '',
    dateOfBirth    TEXT DEFAULT '',
    houseName      TEXT DEFAULT '',
    houseNumber    TEXT DEFAULT '',
    postcode       TEXT DEFAULT '',
    phoneMobile    TEXT DEFAULT '',
    phoneHome      TEXT DEFAULT '',
    emailAddress   TEXT DEFAULT ''
  );
`);

// Seed sample customers if the table is empty
const count = db.prepare('SELECT COUNT(*) AS cnt FROM customers').get();
if (count.cnt === 0) {
  const insert = db.prepare(`
    INSERT INTO customers (firstName, lastName, dateOfBirth, houseName, houseNumber, postcode, phoneMobile, phoneHome, emailAddress)
    VALUES (@firstName, @lastName, @dateOfBirth, @houseName, @houseNumber, @postcode, @phoneMobile, @phoneHome, @emailAddress)
  `);

  const seedData = [
    {
      firstName: 'John',
      lastName: 'Smith',
      dateOfBirth: '1985-03-15',
      houseName: 'Rose Cottage',
      houseNumber: '42',
      postcode: 'SW1A 1AA',
      phoneMobile: '07700900001',
      phoneHome: '02012345678',
      emailAddress: 'john.smith@example.com',
    },
    {
      firstName: 'Jane',
      lastName: 'Doe',
      dateOfBirth: '1990-07-22',
      houseName: 'Oak House',
      houseNumber: '7',
      postcode: 'EC1A 1BB',
      phoneMobile: '07700900002',
      phoneHome: '02087654321',
      emailAddress: 'jane.doe@example.com',
    },
    {
      firstName: 'Robert',
      lastName: 'Johnson',
      dateOfBirth: '1978-11-30',
      houseName: 'The Willows',
      houseNumber: '103',
      postcode: 'M1 1AE',
      phoneMobile: '07700900003',
      phoneHome: '01611234567',
      emailAddress: 'robert.johnson@example.com',
    },
  ];

  for (const customer of seedData) {
    insert.run(customer);
  }

  console.log('Database seeded with sample customers.');
}

module.exports = db;
