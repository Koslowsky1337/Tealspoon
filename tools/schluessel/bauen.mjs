// Setzt die Seite aus Vorlage und der Bibliothek node-forge (BSD-3-Clause) zusammen und prüft sie auf Wunsch.
//   node tools/schluessel/bauen.mjs forge.min.js ausgabe.html          fertige Seite schreiben
//   node tools/schluessel/bauen.mjs --probe ausgabe.html SIGNATUR.txt  mit dem Code der fertigen Seite einen Wegwerfschlüssel erzeugen
import { readFileSync, writeFileSync } from 'node:fs';
import { webcrypto } from 'node:crypto';
import vm from 'node:vm';
const [a, b, c] = process.argv.slice(2);
if (a === '--probe') {
  const scripts = [...readFileSync(b, 'utf8').matchAll(/<script>([\s\S]*?)<\/script>/g)].map(m => m[1]);
  // Umgebung wie im Browser, ohne die Teile von Node, an denen node-forge sich sonst orientiert.
  const page = vm.createContext({ crypto: webcrypto, setTimeout, clearTimeout, console, navigator: {} });
  vm.runInContext('globalThis.window = globalThis; globalThis.self = globalThis;', page);
  scripts.forEach(s => vm.runInContext(s, page));
  const r = await vm.runInContext('tealspoonSchluessel()', page);
  writeFileSync(c, r.signatur);
  console.log('Fingerabdruck ' + r.fingerabdruck);
} else {
  const lib = readFileSync(a, 'utf8').replace(/\n?\/\/# sourceMappingURL=.*\s*$/, '');
  if (lib.includes('</script')) throw new Error('Bibliothek enthält ein Skriptende');
  const page = readFileSync(new URL('vorlage.html', import.meta.url), 'utf8');
  writeFileSync(b, page.replace('/*FORGE*/', () => lib));
}
