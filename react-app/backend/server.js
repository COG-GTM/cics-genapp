const express = require('express');
const cors = require('cors');
const customerRoutes = require('./routes/customers');

const app = express();
const PORT = process.env.PORT || 3001;

app.use(cors({ origin: 'http://localhost:5173' }));
app.use(express.json());

app.use('/api/customers', customerRoutes);

app.get('/api/health', (req, res) => {
  res.json({ status: 'ok' });
});

app.listen(PORT, () => {
  console.log(`GenApp backend running on http://localhost:${PORT}`);
});
