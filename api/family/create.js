import { createFamilyCreateHandler } from '../../lib/family.js';

// POST /api/family/create — body: { state? } → 201 { code, updatedAt }
export default createFamilyCreateHandler();
