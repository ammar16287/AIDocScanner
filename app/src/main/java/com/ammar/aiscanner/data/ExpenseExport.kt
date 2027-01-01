package com.ammar.aiscanner.data

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Writes an expense report (one row per receipt) as CSV or a real Excel .xlsx file. */
object ExpenseExport {

    private val HEADER = listOf("Date", "Merchant", "Category", "Total", "Tax", "Currency", "Document")

    private fun row(d: ScanDocument): List<Any> = listOf(
        d.receiptDate,
        d.merchant,
        d.category,
        d.total.toDoubleOrNull() ?: d.total,
        d.tax.toDoubleOrNull() ?: d.tax,
        d.currency,
        d.title
    )

    fun csv(docs: List<ScanDocument>, out: File): File {
        fun cell(v: Any): String {
            val s = v.toString()
            return if (s.any { it == ',' || it == '"' || it == '\n' }) "\"" + s.replace("\"", "\"\"") + "\"" else s
        }
        val sb = StringBuilder("﻿") // BOM so Excel reads UTF-8
        sb.append(HEADER.joinToString(",")).append("\r\n")
        docs.forEach { d -> sb.append(row(d).joinToString(",") { cell(it) }).append("\r\n") }
        val total = docs.sumOf { it.total.toDoubleOrNull() ?: 0.0 }
        val tax = docs.sumOf { it.tax.toDoubleOrNull() ?: 0.0 }
        sb.append(",TOTAL,,").append("%.2f".format(java.util.Locale.US, total)).append(',')
            .append("%.2f".format(java.util.Locale.US, tax)).append(",,\r\n")
        out.writeText(sb.toString(), Charsets.UTF_8)
        return out
    }

    fun xlsx(docs: List<ScanDocument>, out: File, sheetName: String): File {
        fun esc(s: String) = s.filter { it == '\t' || it == '\n' || it >= ' ' }
            .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
        fun col(i: Int) = ('A' + i).toString()

        val rows = StringBuilder()
        fun addRow(r: Int, cells: List<Any>, bold: Boolean = false) {
            rows.append("<row r=\"$r\">")
            cells.forEachIndexed { c, v ->
                val ref = "${col(c)}$r"
                val style = if (bold) " s=\"1\"" else if (v is Double) " s=\"2\"" else ""
                when (v) {
                    is Double -> rows.append("<c r=\"$ref\"$style><v>$v</v></c>")
                    is String -> if (v.startsWith("=")) {
                        rows.append("<c r=\"$ref\" s=\"${if (bold) 3 else 2}\"><f>${esc(v.drop(1))}</f></c>")
                    } else {
                        rows.append("<c r=\"$ref\" t=\"inlineStr\"$style><is><t xml:space=\"preserve\">${esc(v)}</t></is></c>")
                    }
                    else -> rows.append("<c r=\"$ref\" t=\"inlineStr\"$style><is><t>${esc(v.toString())}</t></is></c>")
                }
            }
            rows.append("</row>")
        }
        addRow(1, HEADER, bold = true)
        docs.forEachIndexed { i, d -> addRow(i + 2, row(d)) }
        val last = docs.size + 1
        if (docs.isNotEmpty()) addRow(last + 1, listOf("", "TOTAL", "", "=SUM(D2:D$last)", "=SUM(E2:E$last)", "", ""), bold = true)

        val sheet = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><cols><col min="1" max="1" width="12" customWidth="1"/><col min="2" max="2" width="28" customWidth="1"/><col min="3" max="3" width="12" customWidth="1"/><col min="4" max="5" width="12" customWidth="1"/><col min="6" max="6" width="10" customWidth="1"/><col min="7" max="7" width="32" customWidth="1"/></cols><sheetData>$rows</sheetData></worksheet>"""
        val safeSheet = esc(sheetName.replace(Regex("[\\\\/?*\\[\\]:]"), " ").take(31))

        ZipOutputStream(out.outputStream()).use { zip ->
            fun put(name: String, content: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            put("[Content_Types].xml", """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/><Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/><Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/></Types>""")
            put("_rels/.rels", """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>""")
            put("xl/workbook.xml", """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets><sheet name="$safeSheet" sheetId="1" r:id="rId1"/></sheets></workbook>""")
            put("xl/_rels/workbook.xml.rels", """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/><Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/></Relationships>""")
            put("xl/styles.xml", """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><fonts count="2"><font><sz val="11"/><name val="Calibri"/></font><font><b/><sz val="11"/><name val="Calibri"/></font></fonts><fills count="2"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill></fills><borders count="1"><border/></borders><cellStyleXfs count="1"><xf/></cellStyleXfs><cellXfs count="4"><xf/><xf fontId="1" applyFont="1"/><xf numFmtId="4" applyNumberFormat="1"/><xf numFmtId="4" fontId="1" applyFont="1" applyNumberFormat="1"/></cellXfs></styleSheet>""")
            put("xl/worksheets/sheet1.xml", sheet)
        }
        return out
    }
}
