export type DocumentTable = {
  name?: string;
  headers?: string[];
  rows?: string[][];
};

export type DocumentSection = {
  heading?: string;
  paragraphs?: string[];
  bullets?: string[];
};

export type DocumentSheet = {
  name?: string;
  rows?: string[][];
};

export type DocumentSlide = {
  title?: string;
  body?: string;
  bullets?: string[];
};

export type DocumentSpec = {
  title?: string;
  subtitle?: string;
  paragraphs?: string[];
  sections?: DocumentSection[];
  tables?: DocumentTable[];
  sheets?: DocumentSheet[];
  slides?: DocumentSlide[];
};

type ZipEntry = { name: string; data: Uint8Array };

export async function generateOfficeFile(format: string, spec: DocumentSpec): Promise<{ bytes: Uint8Array; mimeType: string; extension: string }> {
  const normalized = normalizeFormat(format);
  if (normalized === "docx") return { bytes: zipStore(buildDocxEntries(spec)), mimeType: "application/vnd.openxmlformats-officedocument.wordprocessingml.document", extension: "docx" };
  if (normalized === "xlsx") return { bytes: zipStore(buildXlsxEntries(spec)), mimeType: "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", extension: "xlsx" };
  if (normalized === "csv") return { bytes: utf8(toCsv(spec)), mimeType: "text/csv", extension: "csv" };
  if (normalized === "txt") return { bytes: utf8(toPlainText(spec)), mimeType: "text/plain", extension: "txt" };
  if (normalized === "pptx") return { bytes: await buildPptx(spec), mimeType: "application/vnd.openxmlformats-officedocument.presentationml.presentation", extension: "pptx" };
  throw new Error(`Unsupported generated format: ${format}`);
}

export function normalizeFormat(value: string): string {
  const raw = String(value || "").toLowerCase().trim().replace(/^\./, "");
  if (["word", "doc", "docx"].includes(raw)) return "docx";
  if (["excel", "xls", "xlsx"].includes(raw)) return "xlsx";
  if (["powerpoint", "power point", "ppt", "pptx"].includes(raw)) return "pptx";
  if (["comma-separated-values", "comma separated values"].includes(raw)) return "csv";
  return raw || "docx";
}

function buildDocxEntries(spec: DocumentSpec): ZipEntry[] {
  const paragraphs = [
    spec.title ? `<w:p><w:pPr><w:pStyle w:val="Title"/></w:pPr><w:r><w:t>${xml(spec.title)}</w:t></w:r></w:p>` : "",
    spec.subtitle ? `<w:p><w:pPr><w:pStyle w:val="Subtitle"/></w:pPr><w:r><w:t>${xml(spec.subtitle)}</w:t></w:r></w:p>` : "",
    ...(spec.paragraphs || []).map(p => paragraphXml(p)),
    ...(spec.sections || []).flatMap(section => [
      section.heading ? `<w:p><w:pPr><w:pStyle w:val="Heading1"/></w:pPr><w:r><w:t>${xml(section.heading)}</w:t></w:r></w:p>` : "",
      ...(section.paragraphs || []).map(p => paragraphXml(p)),
      ...(section.bullets || []).map(p => `<w:p><w:pPr><w:pStyle w:val="ListBullet"/></w:pPr><w:r><w:t>${xml(p)}</w:t></w:r></w:p>`)
    ]),
    ...(spec.tables || []).map(tableXml)
  ].filter(Boolean).join("");

  const documentXml = `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:body>${paragraphs || paragraphXml("S AI")}
    <w:sectPr>
      <w:pgSz w:w="11906" w:h="16838"/>
      <w:pgMar w:top="1134" w:right="1134" w:bottom="1134" w:left="1134"/>
    </w:sectPr>
  </w:body>
</w:document>`;

  const stylesXml = `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:style w:type="paragraph" w:default="1" w:styleId="Normal"><w:name w:val="Normal"/><w:rPr><w:rFonts w:ascii="Aptos" w:hAnsi="Aptos"/></w:rPr></w:style>
  <w:style w:type="paragraph" w:styleId="Title"><w:name w:val="Title"/><w:pPr><w:jc w:val="center"/></w:pPr><w:rPr><w:b/><w:sz w:val="36"/></w:rPr></w:style>
  <w:style w:type="paragraph" w:styleId="Subtitle"><w:name w:val="Subtitle"/><w:pPr><w:jc w:val="center"/></w:pPr><w:rPr><w:sz w:val="24"/></w:rPr></w:style>
  <w:style w:type="paragraph" w:styleId="Heading1"><w:name w:val="heading 1"/><w:rPr><w:b/><w:sz w:val="28"/></w:rPr></w:style>
  <w:style w:type="paragraph" w:styleId="ListBullet"><w:name w:val="List Bullet"/><w:pPr><w:numPr><w:ilvl w:val="0"/><w:numId w:val="1"/></w:numPr></w:pPr></w:style>
</w:styles>`;

  const numberingXml = `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:numbering xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:abstractNum w:abstractNumId="0"><w:multiLevelType w:val="hybridMultilevel"/><w:lvl w:ilvl="0"><w:numFmt w:val="bullet"/><w:lvlText w:val="•"/><w:lvlJc w:val="left"/></w:lvl></w:abstractNum>
  <w:num w:numId="1"><w:abstractNumId w:val="0"/></w:num>
</w:numbering>`;

  const contentTypes = `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
  <Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/>
  <Override PartName="/word/numbering.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.numbering+xml"/>
  <Override PartName="/docProps/core.xml" ContentType="application/vnd.openxmlformats-package.core-properties+xml"/>
  <Override PartName="/docProps/app.xml" ContentType="application/vnd.openxmlformats-officedocument.extended-properties+xml"/>
</Types>`;

  const rootRels = `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/package/2006/relationships/metadata/core-properties" Target="docProps/core.xml"/>
  <Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/extended-properties" Target="docProps/app.xml"/>
</Relationships>`;

  const documentRels = `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/numbering" Target="numbering.xml"/>
</Relationships>`;

  return [
    { name: "[Content_Types].xml", data: utf8(contentTypes) },
    { name: "_rels/.rels", data: utf8(rootRels) },
    { name: "word/document.xml", data: utf8(documentXml) },
    { name: "word/_rels/document.xml.rels", data: utf8(documentRels) },
    { name: "word/styles.xml", data: utf8(stylesXml) },
    { name: "word/numbering.xml", data: utf8(numberingXml) },
    { name: "docProps/core.xml", data: utf8(coreProps(spec.title || "S AI Document")) },
    { name: "docProps/app.xml", data: utf8(appProps()) }
  ];
}

function paragraphXml(value: string): string {
  return `<w:p><w:r><w:t xml:space="preserve">${xml(String(value))}</w:t></w:r></w:p>`;
}

function tableXml(table: DocumentTable): string {
  const headers = Array.isArray(table.headers) ? table.headers : [];
  const rows = Array.isArray(table.rows) ? table.rows : [];
  const all = headers.length ? [headers, ...rows] : rows;
  if (!all.length) return "";
  return `<w:tbl><w:tblPr><w:tblBorders><w:top w:val="single" w:sz="4"/><w:left w:val="single" w:sz="4"/><w:bottom w:val="single" w:sz="4"/><w:right w:val="single" w:sz="4"/><w:insideH w:val="single" w:sz="4"/><w:insideV w:val="single" w:sz="4"/></w:tblBorders></w:tblPr>${all.map((row, ri) => `<w:tr>${row.map(cell => `<w:tc><w:tcPr><w:tcW w:w="2400" w:type="dxa"/></w:tcPr>${ri === 0 && headers.length ? `<w:p><w:r><w:rPr><w:b/></w:rPr><w:t>${xml(cell)}</w:t></w:r></w:p>` : paragraphXml(cell)}</w:tc>`).join("")}</w:tr>`).join("")}</w:tbl>`;
}

function coreProps(title: string): string {
  const now = new Date().toISOString();
  return `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<cp:coreProperties xmlns:cp="http://schemas.openxmlformats.org/package/2006/metadata/core-properties" xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:title>${xml(title)}</dc:title><dc:creator>S AI</dc:creator><dcterms:created xmlns:dcterms="http://purl.org/dc/terms/" xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" xsi:type="dcterms:W3CDTF">${now}</dcterms:created></cp:coreProperties>`;
}

function appProps(): string {
  return `<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Properties xmlns="http://schemas.openxmlformats.org/officeDocument/2006/extended-properties"><Application>S AI</Application><AppVersion>7.0</AppVersion></Properties>`;
}

function buildXlsxEntries(spec: DocumentSpec): ZipEntry[] {
  let sheets = Array.isArray(spec.sheets) ? spec.sheets : [];
  if (!sheets.length) {
    const table = spec.tables?.[0];
    const rows = table ? [table.headers || [], ...(table.rows || [])] : [[spec.title || "S AI"], ...(spec.paragraphs || []).map(p => [p])];
    sheets = [{ name: "Sheet1", rows }];
  }
  sheets = sheets.slice(0, 12);

  const sheetOverrides = sheets.map((_, i) => `<Override PartName="/xl/worksheets/sheet${i + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>`).join("");
  const workbookRels = sheets.map((s, i) => `<Relationship Id="rId${i + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet${i + 1}.xml"/>`).join("");
  const sheetXml = sheets.map((s, i) => ({ name: `xl/worksheets/sheet${i + 1}.xml`, data: utf8(xlsxSheetXml(s.rows || [])) }));
  const workbook = `<?xml version="1.0" encoding="UTF-8" standalone="yes"?><workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets>${sheets.map((s, i) => `<sheet name="${xml((s.name || `Sheet${i + 1}`).slice(0, 31))}" sheetId="${i + 1}" r:id="rId${i + 1}"/>`).join("")}</sheets></workbook>`;
  const contentTypes = `<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/><Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>${sheetOverrides}<Override PartName="/docProps/core.xml" ContentType="application/vnd.openxmlformats-package.core-properties+xml"/><Override PartName="/docProps/app.xml" ContentType="application/vnd.openxmlformats-officedocument.extended-properties+xml"/></Types>`;
  const rootRels = `<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/><Relationship Id="rId2" Type="http://schemas.openxmlformats.org/package/2006/relationships/metadata/core-properties" Target="docProps/core.xml"/><Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/extended-properties" Target="docProps/app.xml"/></Relationships>`;
  const workbookRelsXml = `<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">${workbookRels}<Relationship Id="rId${sheets.length + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/></Relationships>`;
  const styles = `<?xml version="1.0" encoding="UTF-8" standalone="yes"?><styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><fonts count="1"><font><sz val="11"/><name val="Aptos"/></font></fonts><fills count="2"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill></fills><borders count="1"><border/></borders><cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs><cellXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellXfs></styleSheet>`;
  return [
    { name: "[Content_Types].xml", data: utf8(contentTypes) },
    { name: "_rels/.rels", data: utf8(rootRels) },
    { name: "xl/workbook.xml", data: utf8(workbook) },
    { name: "xl/_rels/workbook.xml.rels", data: utf8(workbookRelsXml) },
    { name: "xl/styles.xml", data: utf8(styles) },
    ...sheetXml,
    { name: "docProps/core.xml", data: utf8(coreProps(spec.title || "S AI Spreadsheet")) },
    { name: "docProps/app.xml", data: utf8(appProps()) }
  ];
}

function xlsxSheetXml(rows: string[][]): string {
  const safeRows = rows.slice(0, 2000).map(row => Array.isArray(row) ? row.slice(0, 80) : []);
  const body = safeRows.map((row, r) => `<row r="${r + 1}">${row.map((cell, c) => {
    const ref = `${columnName(c + 1)}${r + 1}`;
    const value = String(cell ?? "");
    if (value.trim() !== "" && Number.isFinite(Number(value)) && /^-?\\d+(\\.\\d+)?$/.test(value.trim())) return `<c r="${ref}"><v>${xml(value.trim())}</v></c>`;
    return `<c r="${ref}" t="inlineStr"><is><t xml:space="preserve">${xml(value)}</t></is></c>`;
  }).join("")}</row>`).join("");
  return `<?xml version="1.0" encoding="UTF-8" standalone="yes"?><worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>${body}</sheetData></worksheet>`;
}

function columnName(n: number): string {
  let out = "";
  while (n > 0) { const rem = (n - 1) % 26; out = String.fromCharCode(65 + rem) + out; n = Math.floor((n - 1) / 26); }
  return out;
}

function toCsv(spec: DocumentSpec): string {
  const table = spec.tables?.[0];
  const rows = table ? [table.headers || [], ...(table.rows || [])] : spec.sheets?.[0]?.rows || [[spec.title || "S AI"], ...(spec.paragraphs || []).map(p => [p])];
  return rows.map(row => row.map(v => csvCell(v)).join(",")).join("\r\n") + "\r\n";
}

function toPlainText(spec: DocumentSpec): string {
  const lines: string[] = [];
  if (spec.title) lines.push(spec.title, "");
  if (spec.subtitle) lines.push(spec.subtitle, "");
  lines.push(...(spec.paragraphs || []));
  for (const section of spec.sections || []) {
    if (section.heading) lines.push("", section.heading);
    lines.push(...(section.paragraphs || []));
    for (const bullet of section.bullets || []) lines.push(`• ${bullet}`);
  }
  return lines.join("\n").trim() + "\n";
}

async function buildPptx(spec: DocumentSpec): Promise<Uint8Array> {
  // PptxGenJS documents that its ES module build works in Cloudflare Workers/serverless environments.
  const mod = await import("pptxgenjs");
  const PptxGenJS = (mod as any).default || mod;
  const pptx = new PptxGenJS();
  pptx.layout = "LAYOUT_WIDE";
  pptx.author = "S AI";
  pptx.company = "S AI";
  pptx.subject = spec.title || "S AI Presentation";
  pptx.title = spec.title || "S AI Presentation";
  pptx.rtlMode = true;
  const slides = Array.isArray(spec.slides) && spec.slides.length
    ? spec.slides
    : [{ title: spec.title || "S AI", body: spec.subtitle || "", bullets: spec.paragraphs || [] }];
  for (const item of slides.slice(0, 40)) {
    const slide = pptx.addSlide();
    slide.background = { color: "FFFFFF" };
    slide.addText(String(item.title || ""), { x: 0.55, y: 0.35, w: 12.2, h: 0.65, fontFace: "Aptos", fontSize: 26, bold: true, align: "right", breakLine: false, margin: 0.02, color: "1F2937" });
    const bodyLines = [item.body || "", ...(item.bullets || []).map(b => `• ${b}`)].filter(Boolean).join("\n");
    slide.addText(bodyLines, { x: 0.75, y: 1.25, w: 11.8, h: 5.3, fontFace: "Aptos", fontSize: 18, breakLine: false, rtlMode: true, valign: "top", align: "right", margin: 0.08, color: "374151", fit: "shrink" });
  }
  const result = await pptx.write({ outputType: "uint8array", compression: true });
  return result instanceof Uint8Array ? result : new Uint8Array(result as ArrayBuffer);
}

function csvCell(value: string): string {
  const s = String(value ?? "");
  return /[",\r\n]/.test(s) ? `"${s.replace(/"/g, '""')}"` : s;
}

function xml(value: unknown): string {
  return String(value ?? "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&apos;");
}

function utf8(value: string): Uint8Array { return new TextEncoder().encode(value); }

function zipStore(entries: ZipEntry[]): Uint8Array {
  const localParts: Uint8Array[] = [];
  const centralParts: Uint8Array[] = [];
  let offset = 0;
  for (const entry of entries) {
    const name = utf8(entry.name);
    const data = entry.data;
    const crc = crc32(data);
    const local = new Uint8Array(30 + name.length + data.length);
    const lv = new DataView(local.buffer);
    lv.setUint32(0, 0x04034b50, true);
    lv.setUint16(4, 20, true);
    lv.setUint16(6, 0, true);
    lv.setUint16(8, 0, true);
    lv.setUint16(10, 0, true);
    lv.setUint16(12, 0, true);
    lv.setUint32(14, crc, true);
    lv.setUint32(18, data.length, true);
    lv.setUint32(22, data.length, true);
    lv.setUint16(26, name.length, true);
    lv.setUint16(28, 0, true);
    local.set(name, 30);
    local.set(data, 30 + name.length);
    localParts.push(local);

    const central = new Uint8Array(46 + name.length);
    const cv = new DataView(central.buffer);
    cv.setUint32(0, 0x02014b50, true);
    cv.setUint16(4, 20, true);
    cv.setUint16(6, 20, true);
    cv.setUint16(8, 0, true);
    cv.setUint16(10, 0, true);
    cv.setUint16(12, 0, true);
    cv.setUint16(14, 0, true);
    cv.setUint32(16, crc, true);
    cv.setUint32(20, data.length, true);
    cv.setUint32(24, data.length, true);
    cv.setUint16(28, name.length, true);
    cv.setUint16(30, 0, true);
    cv.setUint16(32, 0, true);
    cv.setUint16(34, 0, true);
    cv.setUint16(36, 0, true);
    cv.setUint32(38, 0, true);
    cv.setUint32(42, offset, true);
    central.set(name, 46);
    centralParts.push(central);
    offset += local.length;
  }
  const centralOffset = offset;
  const centralSize = centralParts.reduce((n, x) => n + x.length, 0);
  const eocd = new Uint8Array(22);
  const ev = new DataView(eocd.buffer);
  ev.setUint32(0, 0x06054b50, true);
  ev.setUint16(4, 0, true);
  ev.setUint16(6, 0, true);
  ev.setUint16(8, entries.length, true);
  ev.setUint16(10, entries.length, true);
  ev.setUint32(12, centralSize, true);
  ev.setUint32(16, centralOffset, true);
  ev.setUint16(20, 0, true);

  const total = centralOffset + centralSize + eocd.length;
  const out = new Uint8Array(total);
  let p = 0;
  for (const part of localParts) { out.set(part, p); p += part.length; }
  for (const part of centralParts) { out.set(part, p); p += part.length; }
  out.set(eocd, p);
  return out;
}

function crc32(data: Uint8Array): number {
  let crc = 0xffffffff;
  for (let i = 0; i < data.length; i++) {
    crc ^= data[i];
    for (let k = 0; k < 8; k++) crc = (crc >>> 1) ^ ((crc & 1) ? 0xedb88320 : 0);
  }
  return (crc ^ 0xffffffff) >>> 0;
}
