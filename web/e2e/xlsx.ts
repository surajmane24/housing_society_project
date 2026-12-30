import { inflateRawSync } from 'node:zlib';

/** The files inside a zip file, by name. Enough for a file that HSP made; the project has no zip library in the front end. */
function unzip(zip: Buffer): Map<string, string> {
  const files = new Map<string, string>();
  const end = zip.lastIndexOf(Buffer.from('PK\x05\x06', 'latin1'));
  let at = zip.readUInt32LE(end + 16); // the list of all files stands at the end of the zip file
  for (let i = zip.readUInt16LE(end + 10); i > 0; i--) {
    const [method, size] = [zip.readUInt16LE(at + 10), zip.readUInt32LE(at + 20)];
    const [name, extra, comment] = [28, 30, 32].map((o) => zip.readUInt16LE(at + o)) as [number, number, number];
    const local = zip.readUInt32LE(at + 42);
    const start = local + 30 + zip.readUInt16LE(local + 26) + zip.readUInt16LE(local + 28);
    const data = zip.subarray(start, start + size);
    files.set(
      zip.toString('utf8', at + 46, at + 46 + name),
      (method === 0 ? data : inflateRawSync(data)).toString('utf8'),
    );
    at += 46 + name + extra + comment;
  }
  return files;
}

const text = (xml: string) =>
  xml
    .replace(/<[^>]*>/g, '')
    .replace(/&lt;/g, '<')
    .replace(/&gt;/g, '>')
    .replace(/&quot;/g, '"')
    .replace(/&amp;/g, '&');

/** The first sheet of an Excel file HSP made: a number cell is a number, a text cell a text, an empty cell ''. Fails on a formula. */
export function sheetRows(file: Buffer): (string | number)[][] {
  const xml = unzip(file).get('xl/worksheets/sheet1.xml');
  if (!xml) throw new Error('The file has no sheet');
  if (/<f[ >]/.test(xml)) throw new Error('The file has a formula');
  return [...xml.matchAll(/<row [^>]*>(.*?)<\/row>/gs)].map((row) => {
    const cells: (string | number)[] = [];
    for (const [, column, about, content = ''] of row[1]!.matchAll(/<c r="([A-Z])\d+"([^>]*?)(?:\/>|>(.*?)<\/c>)/gs)) {
      const type = about!.match(/ t="(\w+)"/)?.[1] ?? 'n';
      if (type !== 'n' && type !== 'inlineStr') throw new Error(`A cell this reader does not know: ${about}`);
      const at = column!.charCodeAt(0) - 65; // a cell without content may be left out of the file
      while (cells.length < at) cells.push('');
      const value = text(content);
      cells[at] = type === 'n' && value !== '' ? Number(value) : value;
    }
    return cells;
  });
}
