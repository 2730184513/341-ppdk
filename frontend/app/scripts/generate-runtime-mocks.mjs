import fs from 'node:fs';
const cases = JSON.parse(fs.readFileSync('src/mocks/cases.json', 'utf8'));
const fixtures = JSON.parse(fs.readFileSync('src/mocks/fixtures.json', 'utf8'));
const routes = cases.map(({ operationId, path, method, declaredStatuses }) => ({
  operationId,
  path,
  method,
  declaredStatuses,
}));
fs.writeFileSync('src/mocks/routes.generated.json', JSON.stringify(routes, null, 2) + '\n');
fs.writeFileSync(
  'src/mocks/seed.generated.json',
  JSON.stringify({ readStudent: fixtures.readStudent, readPlan: fixtures.readPlan }, null, 2) +
    '\n',
);
console.log(`Generated ${routes.length} route descriptors and the minimal virtual teacher seed.`);
