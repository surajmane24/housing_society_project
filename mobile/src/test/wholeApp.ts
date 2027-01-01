import path from 'node:path';
import { appSources } from './appSources';

/** The folder `app` with every page, for `renderRouter`. */
export const APP_DIR = path.resolve(__dirname, '../../app');

/**
 * B-146: a test that opens the real app needs every page of it. With an empty store of Jest (a fresh clone, every run of CI) all of them are compiled when the router
 * asks for them, which was inside the time of the first test. Importing this file compiles and loads them before the time of any test begins; no limit is longer.
 * The modules are the same ones the router gets afterwards, with the mocks of the test.
 */
for (const file of appSources()) {
  // eslint-disable-next-line @typescript-eslint/no-require-imports -- the list of the pages is known only now, and `import()` would end after the first test began
  if (file.startsWith(APP_DIR + path.sep)) require(file);
}
