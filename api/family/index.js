import { createFamilyHandler } from '../../lib/family.js';

// GET /api/family  — read family state   (header: X-Family-Code)
// PUT /api/family  — update family state (header: X-Family-Code, body: { state })
export default createFamilyHandler();
