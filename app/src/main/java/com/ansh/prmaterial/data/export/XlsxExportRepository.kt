package com.ansh.prmaterial.data.export

import com.ansh.prmaterial.domain.model.InventoryRequest
import com.ansh.prmaterial.domain.model.RequestStatus
import com.ansh.prmaterial.domain.repository.ExportRepository
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.inject.Inject

class XlsxExportRepository @Inject constructor() : ExportRepository {
    override suspend fun exportRequests(
        organisationName: String,
        exportDate: String,
        requests: List<InventoryRequest>
    ): ByteArray {
        val rows = buildList {
            add(stringRow(1, listOf(organisationName), style = 1, height = 28))
            add(stringRow(2, listOf("Consolidated inventory requirements · Exported $exportDate"), style = 2))
            add("<row r=\"3\"/> ")
            add(stringRow(4, listOf("S.No", "Date", "Item Description", "Model", "Part Number", "UOM", "Quantity", "Request By", "Remark"), style = 3, height = 24))
            var serial = 1
            var worksheetRow = 5
            requests.filter { it.status != RequestStatus.DRAFT && it.status != RequestStatus.COMPLETED }.forEach { request ->
                request.items.forEach { item ->
                    add(numberRow(worksheetRow++, serial++, listOf(
                        item.date, item.description, item.model.orEmpty(), item.partNumber.orEmpty(),
                        item.uom.label, item.quantity.toString(), request.createdByName, item.remark.orEmpty()
                    )))
                }
            }
        }
        val lastRow = maxOf(4, rows.size)
        val sheet = buildString {
            append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
            append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">")
            append("<dimension ref=\"A1:I$lastRow\"/><sheetViews><sheetView workbookViewId=\"0\"><pane ySplit=\"4\" topLeftCell=\"A5\" activePane=\"bottomLeft\" state=\"frozen\"/><selection pane=\"bottomLeft\" activeCell=\"A5\" sqref=\"A5\"/></sheetView></sheetViews>")
            append("<sheetFormatPr defaultRowHeight=\"19\"/><cols>")
            listOf(8, 14, 36, 18, 22, 12, 14, 24, 38).forEachIndexed { index, width ->
                append("<col min=\"${index + 1}\" max=\"${index + 1}\" width=\"$width\" customWidth=\"1\"/>")
            }
            append("</cols><sheetData>")
            rows.forEach(::append)
            append("</sheetData><autoFilter ref=\"A4:I$lastRow\"/><mergeCells count=\"2\"><mergeCell ref=\"A1:I1\"/><mergeCell ref=\"A2:I2\"/></mergeCells><pageMargins left=\"0.25\" right=\"0.25\" top=\"0.5\" bottom=\"0.5\" header=\"0.2\" footer=\"0.2\"/></worksheet>")
        }
        return ByteArrayOutputStream().use { buffer ->
            ZipOutputStream(buffer, StandardCharsets.UTF_8).use { zip ->
                zip.entry("[Content_Types].xml", CONTENT_TYPES)
                zip.entry("_rels/.rels", ROOT_RELS)
                zip.entry("xl/workbook.xml", WORKBOOK)
                zip.entry("xl/_rels/workbook.xml.rels", WORKBOOK_RELS)
                zip.entry("xl/styles.xml", STYLES)
                zip.entry("xl/worksheets/sheet1.xml", sheet)
            }
            buffer.toByteArray()
        }
    }

    private fun stringRow(row: Int, values: List<String>, style: Int, height: Int? = null): String = buildString {
        append("<row r=\"$row\"")
        height?.let { append(" ht=\"$it\" customHeight=\"1\"") }
        append(">")
        values.forEachIndexed { index, value -> append(stringCell(index + 1, row, value, style)) }
        append("</row>")
    }

    private fun numberRow(row: Int, serial: Int, values: List<String>): String = buildString {
        append("<row r=\"$row\">")
        append("<c r=\"A$row\"><v>$serial</v></c>")
        values.forEachIndexed { index, value ->
            val column = index + 2
            val ref = "${columnName(column)}$row"
            if (column == 7) append("<c r=\"$ref\"><v>${value.toDoubleOrNull() ?: 0.0}</v></c>")
            else append(stringCell(column, row, value, 0))
        }
        append("</row>")
    }

    private fun stringCell(column: Int, row: Int, value: String, style: Int): String =
        "<c r=\"${columnName(column)}$row\" t=\"inlineStr\" s=\"$style\"><is><t xml:space=\"preserve\">${value.xmlEscape()}</t></is></c>"

    private fun columnName(column: Int): String = ('A'.code + column - 1).toChar().toString()

    private fun String.xmlEscape(): String {
        val source = this
        return buildString {
        var index = 0
        while (index < source.length) {
            val codePoint = source.codePointAt(index)
            val validXmlCharacter = codePoint == 0x9 || codePoint == 0xA || codePoint == 0xD ||
                codePoint in 0x20..0xD7FF || codePoint in 0xE000..0xFFFD || codePoint in 0x10000..0x10FFFF
            if (validXmlCharacter) when (codePoint) {
                '&'.code -> append("&amp;")
                '<'.code -> append("&lt;")
                '>'.code -> append("&gt;")
                '"'.code -> append("&quot;")
                '\''.code -> append("&apos;")
                else -> appendCodePoint(codePoint)
            }
            index += Character.charCount(codePoint)
        }
        }
    }

    private fun ZipOutputStream.entry(name: String, contents: String) {
        putNextEntry(ZipEntry(name))
        write(contents.toByteArray(StandardCharsets.UTF_8))
        closeEntry()
    }

    private companion object {
        const val CONTENT_TYPES = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/><Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/><Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/></Types>"""
        const val ROOT_RELS = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>"""
        const val WORKBOOK = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets><sheet name="Consolidated Items" sheetId="1" r:id="rId1"/></sheets></workbook>"""
        const val WORKBOOK_RELS = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/><Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/></Relationships>"""
        const val STYLES = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><fonts count="4"><font><sz val="11"/><name val="Aptos"/></font><font><b/><sz val="17"/><color rgb="FF18243A"/><name val="Aptos Display"/></font><font><sz val="10"/><color rgb="FF58677D"/><name val="Aptos"/></font><font><b/><sz val="10"/><color rgb="FFFFFFFF"/><name val="Aptos"/></font></fonts><fills count="3"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill><fill><patternFill patternType="solid"><fgColor rgb="FF2457C5"/><bgColor indexed="64"/></patternFill></fill></fills><borders count="2"><border><left/><right/><top/><bottom/><diagonal/></border><border><left style="thin"><color rgb="FFDCE2EC"/></left><right style="thin"><color rgb="FFDCE2EC"/></right><top style="thin"><color rgb="FFDCE2EC"/></top><bottom style="thin"><color rgb="FFDCE2EC"/></bottom><diagonal/></border></borders><cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs><cellXfs count="4"><xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyBorder="1"/><xf numFmtId="0" fontId="1" fillId="0" borderId="0" xfId="0" applyFont="1"/><xf numFmtId="0" fontId="2" fillId="0" borderId="0" xfId="0" applyFont="1"/><xf numFmtId="0" fontId="3" fillId="2" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1"/></cellXfs><cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles></styleSheet>"""
    }
}
