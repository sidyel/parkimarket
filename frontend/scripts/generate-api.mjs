// Régénère src/app/api depuis l'OpenAPI du backend (npm run api:generate, backend lancé).
// La génération se fait à part : le client existant n'est remplacé que si elle réussit.
import { spawnSync } from 'node:child_process';
import { cpSync, rmSync } from 'node:fs';

const spec = process.env.API_SPEC_URL ?? 'http://localhost:8080/v3/api-docs';
const temporary = '.angular/api-generated';
const target = 'src/app/api';

rmSync(temporary, { recursive: true, force: true });
const result = spawnSync(
  process.execPath,
  [
    'node_modules/@openapitools/openapi-generator-cli/main.js',
    'generate',
    '--input-spec',
    spec,
    '--generator-name',
    'typescript-angular',
    '--output',
    temporary,
    '--additional-properties',
    'ngVersion=21.0.0,providedIn=root,fileNaming=kebab-case,stringEnums=true',
    '--global-property',
    'apiDocs=false,modelDocs=false',
  ],
  { stdio: 'inherit' },
);
if (result.status !== 0) {
  process.exit(result.status ?? 1);
}
for (const extra of ['git_push.sh', '.gitignore', 'README.md', '.openapi-generator-ignore']) {
  rmSync(`${temporary}/${extra}`, { force: true });
}
rmSync(target, { recursive: true, force: true });
cpSync(temporary, target, { recursive: true });
