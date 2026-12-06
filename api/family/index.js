import { createFamilyHandler } from '../../lib/family.js';

// GET /api/family — read both family documents   (header: X-Family-Code, optional X-Family-Revs: "<main>,<recipes>")
// PUT /api/family — save one document if unchanged (header: X-Family-Code, body: { doc?: 'main'|'recipes', state, baseRev? })
export default createFamilyHandler();
