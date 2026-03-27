from __future__ import annotations

from pathlib import Path
from zipfile import ZIP_DEFLATED, ZipFile
from xml.sax.saxutils import escape

ROOT = Path(__file__).resolve().parents[1]
OUTPUT_XLSX = ROOT / "admin" / "question-import-template.xlsx"
OUTPUT_CSV = ROOT / "admin" / "question-import-template.csv"

HEADERS = [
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

ROWS = [
    HEADERS,
    [
        "根据《保险业条例》，以下哪项不属于授权保险人的基本要求？",
        "维持足够偿付能力",
        "具备良好公司管治",
        "必须保证所有产品零投诉",
        "遵守监管机构要求",
        "",
        "",
        "C",
        "监管要求关注偿付能力、治理与合规，不要求零投诉。",
        "1",
        "0",
        "3",
        "Ch 3: 规管架构",
    ],
    [
        "以下哪项属于最高诚信原则（Utmost Good Faith）的体现？",
        "投保人如实披露重大事实",
        "保险人无条件赔付所有损失",
        "代理人可替客户隐瞒病史",
        "保单签发后无需再披露信息",
        "",
        "",
        "A",
        "最高诚信原则要求投保人和保险人如实披露重大事实。",
        "0",
        "1",
        "2",
        "Ch 2: 保险原则",
    ],
    [
        "【可选】也支持使用“选项”列传 JSON，但更建议直接填 A-F 列。",
        "",
        "",
        "",
        "",
        "",
        "",
        "A,B",
        "多选题可用英文逗号分隔，如 A,B。",
        "1",
        "0",
        "1",
        "Ch 1: 风险及保险",
    ],
]


def col_name(index: int) -> str:
    name = ""
    index += 1
    while index:
        index, remainder = divmod(index - 1, 26)
        name = chr(65 + remainder) + name
    return name


INLINE_STR = "inlineStr"
NUMERIC_COLUMNS = {9, 10, 11}


def build_sheet_xml(rows: list[list[str]]) -> str:
    sheet_rows: list[str] = []
    for row_index, row in enumerate(rows, start=1):
        cells: list[str] = []
        for column_index, value in enumerate(row):
            reference = f"{col_name(column_index)}{row_index}"
            value = "" if value is None else str(value)
            if column_index in NUMERIC_COLUMNS and value.strip().isdigit():
                cells.append(f'<c r="{reference}"><v>{value}</v></c>')
            else:
                cells.append(
                    f'<c r="{reference}" t="{INLINE_STR}"><is><t>{escape(value)}</t></is></c>'
                )
        sheet_rows.append(f'<row r="{row_index}">{"".join(cells)}</row>')

    dimension = f"A1:{col_name(len(rows[0]) - 1)}{len(rows)}"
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


WORKBOOK_XML = '''<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"
          xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
    <sheet name="题库导入模板" sheetId="1" r:id="rId1"/>
  </sheets>
</workbook>
'''

WORKBOOK_RELS_XML = '''<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1"
                Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet"
                Target="worksheets/sheet1.xml"/>
  <Relationship Id="rId2"
                Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles"
                Target="styles.xml"/>
</Relationships>
'''

ROOT_RELS_XML = '''<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1"
                Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument"
                Target="xl/workbook.xml"/>
</Relationships>
'''

CONTENT_TYPES_XML = '''<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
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
'''

STYLES_XML = '''<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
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
  <cellXfs count="1">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
  </cellXfs>
  <cellStyles count="1">
    <cellStyle name="Normal" xfId="0" builtinId="0"/>
  </cellStyles>
</styleSheet>
'''


def write_csv(rows: list[list[str]]) -> None:
    lines = []
    for row in rows:
        escaped = []
        for value in row:
            text = "" if value is None else str(value)
            text = text.replace('"', '""')
            escaped.append(f'"{text}"')
        lines.append(",".join(escaped))
    OUTPUT_CSV.write_text("\ufeff" + "\n".join(lines) + "\n", encoding="utf-8")



def write_xlsx(rows: list[list[str]]) -> None:
    OUTPUT_XLSX.parent.mkdir(parents=True, exist_ok=True)
    with ZipFile(OUTPUT_XLSX, "w", compression=ZIP_DEFLATED) as zf:
        zf.writestr("[Content_Types].xml", CONTENT_TYPES_XML)
        zf.writestr("_rels/.rels", ROOT_RELS_XML)
        zf.writestr("xl/workbook.xml", WORKBOOK_XML)
        zf.writestr("xl/_rels/workbook.xml.rels", WORKBOOK_RELS_XML)
        zf.writestr("xl/styles.xml", STYLES_XML)
        zf.writestr("xl/worksheets/sheet1.xml", build_sheet_xml(rows))


if __name__ == "__main__":
    write_csv(ROWS)
    write_xlsx(ROWS)
    print(f"已生成: {OUTPUT_XLSX}")
    print(f"已生成: {OUTPUT_CSV}")
