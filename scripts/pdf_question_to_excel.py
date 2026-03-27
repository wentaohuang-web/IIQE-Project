from __future__ import annotations

import argparse
import re
import sys
from dataclasses import dataclass
from pathlib import Path
from typing import Iterable
from xml.etree import ElementTree as ET
from zipfile import ZIP_DEFLATED, ZipFile
from xml.sax.saxutils import escape

USAGE_TEXT = """用法示例:
1) 使用默认路径运行
   python scripts/pdf_question_to_excel.py

2) 指定输入 PDF、模板和输出路径
   python scripts/pdf_question_to_excel.py --pdf "d:\\OneDrive\\web\\vpower_admin\\IIQE\\pdf\\P1_03.pdf" --template "d:\\OneDrive\\web\\vpower_admin\\IIQE\\admin\\question-import-template.xlsx" --output "d:\\OneDrive\\web\\vpower_admin\\IIQE\\admin\\P1_03-question-import.xlsx"

3) 设定导入默认值
   python scripts/pdf_question_to_excel.py --difficulty 1 --must-do 0 --chapter-id 3
"""


NS_MAIN = {"a": "http://schemas.openxmlformats.org/spreadsheetml/2006/main"}
NS_REL = {"r": "http://schemas.openxmlformats.org/officeDocument/2006/relationships"}
NS_PKG = {"p": "http://schemas.openxmlformats.org/package/2006/relationships"}
DEFAULT_HEADERS = [
    "题目",
    "A",
    "B",
    "C",
    "D",
    "E",
    "F",
    "正确答案",
    "解析",
    "难度",
    "是否押题",
    "章节ID",
    "参考章节",
]
HEADER_ALIASES = {
    "题目": "题目",
    "题干": "题目",
    "content": "题目",
    "A": "A",
    "B": "B",
    "C": "C",
    "D": "D",
    "E": "E",
    "F": "F",
    "正确答案": "正确答案",
    "答案": "正确答案",
    "answer": "正确答案",
    "解析": "解析",
    "analysis": "解析",
    "难度": "难度",
    "difficulty": "难度",
    "是否押题": "是否押题",
    "isMustDo": "是否押题",
    "章节ID": "章节ID",
    "chapterId": "章节ID",
    "参考章节": "参考章节",
    "参考": "参考章节",
    "reference": "参考章节",
}
INLINE_STR = "inlineStr"
NUMERIC_HEADERS = {"难度", "是否押题", "章节ID"}


@dataclass
class QuestionRecord:
    number: int
    reference: str
    content: str
    options: dict[str, str]
    answer: str
    analysis: str


def parse_args() -> argparse.Namespace:
    root = Path(__file__).resolve().parents[1]
    default_pdf = root / "pdf" / "P1_01.pdf"
    default_template = root / "admin" / "question-import-template.xlsx"
    default_output = root / "admin" / f"{default_pdf.stem}-question-import.xlsx"
    parser = argparse.ArgumentParser(
        description="将题库 PDF 解析为与题目导入模板一致的 Excel 文件，并清洗文本格式。",
        epilog=USAGE_TEXT,
        formatter_class=argparse.RawTextHelpFormatter,
    )
    parser.add_argument("--pdf", default=str(default_pdf), help=f"输入 PDF 路径，默认: {default_pdf}")
    parser.add_argument(
        "--template",
        default=str(default_template),
        help=f"模板文件路径（xlsx/csv），默认: {default_template}",
    )
    parser.add_argument("--output", default=str(default_output), help=f"输出 xlsx 路径，默认: {default_output}")
    parser.add_argument("--difficulty", default="1", help="难度列默认值，默认: 1")
    parser.add_argument("--must-do", dest="must_do", default="0", help="是否押题默认值，默认: 0")
    parser.add_argument("--chapter-id", dest="chapter_id", default="", help="章节ID默认值，默认: 空")
    return parser.parse_args()


def normalize_space(text: str) -> str:
    text = text.replace("\u3000", " ").replace("\xa0", " ")
    text = re.sub(r"\s+", " ", text).strip()
    text = re.sub(r"(?<=[\u4e00-\u9fff])\s+(?=[\u4e00-\u9fff])", "", text)
    text = re.sub(r"(?<=[\u4e00-\u9fff])\s+(?=[，。；：！？、）】》」』])", "", text)
    text = re.sub(r"(?<=[（【《「『])\s+(?=[\u4e00-\u9fff])", "", text)
    text = re.sub(r"\s+([，。；：！？、）】》」』])", r"\1", text)
    text = re.sub(r"([（【《「『])\s+", r"\1", text)
    return text.strip()


def normalize_lines(text: str) -> list[str]:
    return [line for line in (normalize_space(part) for part in text.splitlines()) if line]


def normalize_paragraph(text: str) -> str:
    return normalize_space(" ".join(normalize_lines(text)))


def normalize_enumerated_paragraph(lines: list[str]) -> str:
    segments: list[str] = []
    current = ""
    for raw_line in lines:
        line = normalize_space(raw_line)
        if not line:
            continue
        marker = re.match(r"^([ivxlcdm]+)([.)])\s*(.*)$", line, flags=re.IGNORECASE)
        if marker:
            line = f"{marker.group(1).lower()}{marker.group(2)} {marker.group(3).strip()}".rstrip()
            if current:
                segments.append(current)
            current = line
            continue
        if current:
            current = normalize_space(f"{current} {line}")
        else:
            current = line
    if current:
        segments.append(current)
    return "\n".join(segments)


def normalize_option_text(text: str) -> str:
    value = normalize_space(text)
    value = re.sub(r"\s*,\s*", ", ", value)
    value = re.sub(r"\s*;\s*", "; ", value)
    value = re.sub(r"\s*/\s*", " / ", value)
    value = re.sub(r"(?i)\b([ivxlcdm]+)\.\s*", lambda m: f"{m.group(1).lower()}. ", value)
    value = re.sub(r"\s{2,}", " ", value).strip()
    return value


def load_headers(template_path: Path) -> list[str]:
    if template_path.suffix.lower() == ".csv":
        header_line = template_path.read_text(encoding="utf-8-sig").splitlines()[0]
        return [cell.strip().strip('"') for cell in header_line.split(",")]
    if template_path.suffix.lower() != ".xlsx":
        return DEFAULT_HEADERS.copy()
    try:
        with ZipFile(template_path) as zf:
            workbook = ET.fromstring(zf.read("xl/workbook.xml"))
            rels = ET.fromstring(zf.read("xl/_rels/workbook.xml.rels"))
            first_sheet = workbook.find(".//a:sheets/a:sheet", NS_MAIN)
            if first_sheet is None:
                return DEFAULT_HEADERS.copy()
            rid = first_sheet.attrib.get(f"{{{NS_REL['r']}}}id", "")
            target = None
            for rel in rels.findall("p:Relationship", NS_PKG):
                if rel.attrib.get("Id") == rid:
                    target = rel.attrib.get("Target")
                    break
            if not target:
                return DEFAULT_HEADERS.copy()
            shared_strings = load_shared_strings(zf)
            sheet_xml = ET.fromstring(zf.read(f"xl/{target}".replace("xl/xl/", "xl/")))
            row = sheet_xml.find(".//a:sheetData/a:row", NS_MAIN)
            if row is None:
                return DEFAULT_HEADERS.copy()
            headers = [read_xlsx_cell(cell, shared_strings) for cell in row.findall("a:c", NS_MAIN)]
            return headers or DEFAULT_HEADERS.copy()
    except Exception:
        return DEFAULT_HEADERS.copy()


def load_shared_strings(zf: ZipFile) -> list[str]:
    if "xl/sharedStrings.xml" not in zf.namelist():
        return []
    root = ET.fromstring(zf.read("xl/sharedStrings.xml"))
    values: list[str] = []
    for item in root.findall("a:si", NS_MAIN):
        values.append(normalize_paragraph("".join(item.itertext())))
    return values


def read_xlsx_cell(cell: ET.Element, shared_strings: list[str]) -> str:
    cell_type = cell.attrib.get("t")
    if cell_type == "inlineStr":
        inline = cell.find("a:is", NS_MAIN)
        return normalize_paragraph("".join(inline.itertext()) if inline is not None else "")
    value = cell.findtext("a:v", default="", namespaces=NS_MAIN)
    if cell_type == "s" and value.isdigit():
        index = int(value)
        return shared_strings[index] if 0 <= index < len(shared_strings) else ""
    return normalize_paragraph(value)


def parse_pdf(pdf_path: Path) -> list[QuestionRecord]:
    try:
        import fitz
    except ImportError as exc:
        raise SystemExit("缺少 PyMuPDF（fitz）依赖，无法解析该 PDF。") from exc
    doc = fitz.open(pdf_path)
    records: list[QuestionRecord] = []
    errors: list[str] = []
    for page_index in range(doc.page_count):
        page = doc.load_page(page_index)
        page_records = parse_page(page)
        for record in page_records:
            try:
                validate_record(record)
                records.append(record)
            except ValueError as exc:
                errors.append(str(exc))
    if errors:
        detail = " | ".join(errors[:10])
        raise ValueError(f"解析失败，共 {len(errors)} 条异常：{detail}")
    if not records:
        raise ValueError("未从 PDF 中解析出任何题目")
    return records


def deduplicate_records(records: list[QuestionRecord]) -> tuple[list[QuestionRecord], int]:
    result: list[QuestionRecord] = []
    seen: set[str] = set()
    removed = 0
    for record in records:
        key = normalize_space(record.content).lower()
        if key in seen:
            removed += 1
            continue
        seen.add(key)
        result.append(record)
    return result, removed


def parse_page(page) -> list[QuestionRecord]:
    blocks = []
    page_height = float(page.rect.height)
    for item in page.get_text("blocks", sort=True):
        x0, y0, x1, y1, text, *_ = item
        if y1 <= 70 or y0 >= page_height - 50:
            continue
        text = text.strip()
        if not text:
            continue
        blocks.append({"x0": float(x0), "y0": float(y0), "x1": float(x1), "y1": float(y1), "text": text})
    meta_blocks = []
    for block in blocks:
        if block["x0"] >= 110:
            continue
        meta = parse_meta_block(block["text"])
        if meta:
            meta_blocks.append({**block, **meta})
    meta_blocks.sort(key=lambda item: item["y0"])
    if len(meta_blocks) < 2:
        return []
    question_blocks = [block for block in blocks if 110 <= block["x0"] < 370]
    analysis_blocks = [block for block in blocks if 370 <= block["x0"] < 560]
    answer_blocks = [block for block in blocks if block["x0"] >= 560]
    records: list[QuestionRecord] = []
    for index, meta in enumerate(meta_blocks):
        start_y = 60 if index == 0 else meta_blocks[index - 1]["y0"] + 18
        end_y = min(page_height - 50, meta["y0"] + 28)
        question_text = "\n".join(block["text"] for block in question_blocks if start_y <= block["y0"] < end_y)
        row_analysis_blocks = [block for block in analysis_blocks if start_y <= block["y0"] < end_y]
        row_answer_blocks = [block for block in answer_blocks if start_y <= block["y0"] < end_y]
        answer = find_answer(row_answer_blocks)
        analysis_text, answer = extract_analysis_and_answer(row_analysis_blocks, answer)
        content, options = parse_question_block(question_text)
        records.append(
            QuestionRecord(
                number=meta["number"],
                reference=meta["reference"],
                content=content,
                options=options,
                answer=answer,
                analysis=analysis_text,
            )
        )
    return records


def parse_meta_block(text: str) -> dict[str, object] | None:
    lines = normalize_lines(text)
    if not lines:
        return None
    number: int | None = None
    reference = ""
    for idx, line in enumerate(lines):
        if re.fullmatch(r"\d+", line):
            number = int(line)
            for candidate in lines[idx + 1 :]:
                if candidate in {".", "·"}:
                    continue
                if candidate.startswith("(") and candidate.endswith(")"):
                    continue
                if re.fullmatch(r"_+", candidate):
                    continue
                reference = candidate
                break
            break
    if number is None:
        return None
    return {"number": number, "reference": reference}


def find_answer(answer_blocks: Iterable[dict[str, object]]) -> str:
    for block in answer_blocks:
        text = normalize_paragraph(str(block["text"]))
        if re.fullmatch(r"[A-F]", text):
            return text
    return ""


def extract_analysis_and_answer(blocks: list[dict[str, object]], answer: str) -> tuple[str, str]:
    parts: list[str] = []
    for block in blocks:
        lines = normalize_lines(str(block["text"]))
        if lines and re.fullmatch(r"[A-F]", lines[-1]) and not answer:
            answer = lines.pop()
        parts.append("\n".join(lines))
    analysis = normalize_paragraph("\n".join(parts))
    if answer:
        analysis = re.sub(rf"(?:\s+|^){re.escape(answer)}$", "", analysis).strip()
    if answer and re.fullmatch(r"[A-Z]", analysis):
        analysis = ""
    return analysis, answer


def parse_question_block(text: str) -> tuple[str, dict[str, str]]:
    lines = normalize_lines(text)
    content_lines: list[str] = []
    options: dict[str, str] = {}
    current_label = ""
    for line in lines:
        match = re.match(r"^([A-Fa-f])[)）\.]\s*(.*)$", line)
        if match:
            current_label = match.group(1).upper()
            options[current_label] = normalize_option_text(match.group(2).strip())
            continue
        if current_label:
            existing = options.get(current_label, "")
            options[current_label] = normalize_option_text(f"{existing} {line}".strip())
            continue
        content_lines.append(line)
    content = normalize_enumerated_paragraph(content_lines)
    clean_options = {label: normalize_option_text(value) for label, value in options.items() if normalize_option_text(value)}
    return content, clean_options


def validate_record(record: QuestionRecord) -> None:
    if not record.content:
        raise ValueError(f"第 {record.number} 题缺少题目")
    if len(record.options) < 2:
        raise ValueError(f"第 {record.number} 题选项数量不足")
    if not record.answer or not re.fullmatch(r"[A-F](?:,[A-F])*", record.answer):
        raise ValueError(f"第 {record.number} 题答案格式异常: {record.answer or '空'}")
    labels = set(record.options)
    for label in record.answer.split(","):
        if label not in labels:
            raise ValueError(f"第 {record.number} 题答案 {label} 不在选项中")


def map_headers(headers: list[str]) -> list[str]:
    mapped: list[str] = []
    for header in headers:
        key = normalize_paragraph(header)
        mapped.append(HEADER_ALIASES.get(key, key))
    return mapped


def build_rows(records: list[QuestionRecord], headers: list[str], difficulty: str, must_do: str, chapter_id: str) -> list[list[str]]:
    canonical_headers = map_headers(headers)
    rows: list[list[str]] = [headers]
    for record in records:
        values = {
            "题目": record.content,
            "A": record.options.get("A", ""),
            "B": record.options.get("B", ""),
            "C": record.options.get("C", ""),
            "D": record.options.get("D", ""),
            "E": record.options.get("E", ""),
            "F": record.options.get("F", ""),
            "正确答案": record.answer,
            "解析": record.analysis,
            "难度": difficulty,
            "是否押题": must_do,
            "章节ID": chapter_id,
            "参考章节": record.reference,
        }
        rows.append([values.get(header, values.get(HEADER_ALIASES.get(header, ""), "")) for header in canonical_headers])
    return rows


def col_name(index: int) -> str:
    result = ""
    number = index + 1
    while number:
        number, remainder = divmod(number - 1, 26)
        result = chr(65 + remainder) + result
    return result


def build_sheet_xml(rows: list[list[str]], headers: list[str]) -> str:
    sheet_rows: list[str] = []
    for row_index, row in enumerate(rows, start=1):
        cells: list[str] = []
        for column_index, value in enumerate(row):
            reference = f"{col_name(column_index)}{row_index}"
            text = "" if value is None else str(value)
            header_name = headers[column_index] if column_index < len(headers) else ""
            normalized_header = HEADER_ALIASES.get(header_name, header_name)
            if row_index > 1 and normalized_header in NUMERIC_HEADERS and text.strip().isdigit():
                cells.append(f'<c r="{reference}"><v>{text.strip()}</v></c>')
            else:
                cells.append(
                    f'<c r="{reference}" s="1" t="{INLINE_STR}"><is><t xml:space="preserve">{escape(text)}</t></is></c>'
                )
        sheet_rows.append(f'<row r="{row_index}">{"".join(cells)}</row>')
    dimension = f"A1:{col_name(len(headers) - 1)}{len(rows)}"
    return (
        '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>'
        '<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">'
        f'<dimension ref="{dimension}"/>'
        '<sheetViews><sheetView workbookViewId="0"/></sheetViews>'
        '<sheetFormatPr defaultRowHeight="18"/>'
        '<cols>'
        '<col min="1" max="1" width="40" customWidth="1"/>'
        '<col min="2" max="7" width="22" customWidth="1"/>'
        '<col min="8" max="8" width="12" customWidth="1"/>'
        '<col min="9" max="9" width="40" customWidth="1"/>'
        '<col min="10" max="13" width="14" customWidth="1"/>'
        '</cols>'
        '<sheetData>'
        f'{"".join(sheet_rows)}'
        '</sheetData>'
        '</worksheet>'
    )


WORKBOOK_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"
          xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
    <sheet name="题库导入" sheetId="1" r:id="rId1"/>
  </sheets>
</workbook>
"""

WORKBOOK_RELS_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1"
                Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet"
                Target="worksheets/sheet1.xml"/>
  <Relationship Id="rId2"
                Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles"
                Target="styles.xml"/>
</Relationships>
"""

ROOT_RELS_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1"
                Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument"
                Target="xl/workbook.xml"/>
</Relationships>
"""

CONTENT_TYPES_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml"
            ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml"
            ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/styles.xml"
            ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
</Types>
"""

STYLES_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <fonts count="1">
    <font>
      <sz val="11"/>
      <name val="Calibri"/>
    </font>
  </fonts>
  <fills count="2">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="gray125"/></fill>
  </fills>
  <borders count="1">
    <border><left/><right/><top/><bottom/><diagonal/></border>
  </borders>
  <cellStyleXfs count="1">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0"/>
  </cellStyleXfs>
  <cellXfs count="2">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0" applyAlignment="1">
      <alignment wrapText="1" vertical="top"/>
    </xf>
  </cellXfs>
  <cellStyles count="1">
    <cellStyle name="Normal" xfId="0" builtinId="0"/>
  </cellStyles>
</styleSheet>
"""


def write_xlsx(output_path: Path, rows: list[list[str]]) -> None:
    headers = rows[0]
    output_path.parent.mkdir(parents=True, exist_ok=True)
    with ZipFile(output_path, "w", compression=ZIP_DEFLATED) as zf:
        zf.writestr("[Content_Types].xml", CONTENT_TYPES_XML)
        zf.writestr("_rels/.rels", ROOT_RELS_XML)
        zf.writestr("xl/workbook.xml", WORKBOOK_XML)
        zf.writestr("xl/_rels/workbook.xml.rels", WORKBOOK_RELS_XML)
        zf.writestr("xl/styles.xml", STYLES_XML)
        zf.writestr("xl/worksheets/sheet1.xml", build_sheet_xml(rows, headers))


def main() -> int:
    args = parse_args()
    pdf_path = Path(args.pdf).resolve()
    template_path = Path(args.template).resolve()
    output_path = Path(args.output).resolve()
    headers = load_headers(template_path)
    records = parse_pdf(pdf_path)
    deduped_records, removed_count = deduplicate_records(records)
    rows = build_rows(deduped_records, headers, args.difficulty.strip(), args.must_do.strip(), args.chapter_id.strip())
    write_xlsx(output_path, rows)
    print(f"已解析题目数量: {len(records)}")
    print(f"去重后题目数量: {len(deduped_records)}")
    print(f"移除重复题目数量: {removed_count}")
    print(f"输出文件: {output_path}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
