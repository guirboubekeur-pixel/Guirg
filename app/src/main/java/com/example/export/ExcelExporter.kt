package com.example.export

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.data.BoreholeRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Generates a standards-compliant Microsoft Excel (.xlsx) OOXML workbook
 * configured with right-to-left (RTL) Arabic sheet layout, styled header,
 * alternating zebra rows, frozen header, auto-filter, and wrapped cells.
 * Zero heavy external dependencies required.
 */
object ExcelExporter {

    val COLUMN_HEADERS = listOf(
        "م",
        "اسم المنقب / البئر",
        "اسم المالك / المستثمر",
        "رقم الرخصة / المرجع",
        "الموقع / البلدية / الولاية",
        "إحداثيات المنقب",
        "نظام الإحداثيات",
        "إحداثيات الأرض",
        "التدفق",
        "المساحة",
        "العمق الكلي",
        "منسوب الماء",
        "قطر التغليف",
        "تفاصيل المضخة",
        "الاستعمال",
        "الطبقة المائية",
        "تاريخ الحفر",
        "الحالة",
        "بيانات وملاحظات إضافية",
        "مصدر الإدخال",
        "تاريخ التسجيل"
    )

    private val COLUMN_WIDTHS = listOf(
        6, 22, 22, 16, 22, 26, 14, 34, 14, 14, 14, 14, 14, 24, 16, 18, 14, 14, 42, 14, 18
    )

    fun suggestFileName(): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        return "سجل_المناقب_$stamp.xlsx"
    }

    suspend fun writeToUri(
        context: Context,
        uri: Uri,
        records: List<BoreholeRecord>
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val out = context.contentResolver.openOutputStream(uri)
                ?: return@withContext Result.failure(IllegalStateException("تعذّر فتح مسار الحفظ المحدد."))
            out.use { stream ->
                writeXlsx(stream, records)
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun createShareableExcelUri(
        context: Context,
        records: List<BoreholeRecord>
    ): Result<Pair<Uri, String>> = withContext(Dispatchers.IO) {
        try {
            val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val fileName = suggestFileName()
            val file = File(exportsDir, fileName)
            FileOutputStream(file).use { stream ->
                writeXlsx(stream, records)
            }
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            Result.success(uri to fileName)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun writeXlsx(outputStream: OutputStream, records: List<BoreholeRecord>) {
        val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)

        ZipOutputStream(outputStream).use { zip ->
            zip.addXmlEntry("[Content_Types].xml", CONTENT_TYPES_XML)
            zip.addXmlEntry("_rels/.rels", ROOT_RELS_XML)
            zip.addXmlEntry("xl/workbook.xml", WORKBOOK_XML)
            zip.addXmlEntry("xl/_rels/workbook.xml.rels", WORKBOOK_RELS_XML)
            zip.addXmlEntry("xl/styles.xml", STYLES_XML)
            zip.addXmlEntry("xl/worksheets/sheet1.xml", buildSheetXml(records, dateFormat))
        }
    }

    private fun ZipOutputStream.addXmlEntry(name: String, xml: String) {
        putNextEntry(ZipEntry(name))
        write(xml.toByteArray(Charsets.UTF_8))
        closeEntry()
    }

    private fun buildSheetXml(
        records: List<BoreholeRecord>,
        dateFormat: SimpleDateFormat
    ): String = buildString {
        val lastCol = columnLetter(COLUMN_HEADERS.size - 1)
        val lastRow = records.size + 1

        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
        append("""<dimension ref="A1:$lastCol$lastRow"/>""")
        append("""<sheetViews>""")
        append("""<sheetView rightToLeft="1" tabSelected="1" workbookViewId="0">""")
        append("""<pane ySplit="1" topLeftCell="A2" activePane="bottomLeft" state="frozen"/>""")
        append("""</sheetView>""")
        append("""</sheetViews>""")
        append("""<sheetFormatPr defaultRowHeight="22"/>""")

        // Column widths
        append("""<cols>""")
        COLUMN_WIDTHS.forEachIndexed { index, width ->
            val col = index + 1
            append("""<col min="$col" max="$col" width="$width" customWidth="1"/>""")
        }
        append("""</cols>""")

        append("""<sheetData>""")
        // Header row (style s="1")
        append("""<row r="1" ht="30" customHeight="1">""")
        COLUMN_HEADERS.forEachIndexed { colIdx, header ->
            val ref = "${columnLetter(colIdx)}1"
            appendInlineStringCell(ref, styleIndex = 1, value = header)
        }
        append("""</row>""")

        // Data rows
        records.forEachIndexed { rowIdx, record ->
            val excelRow = rowIdx + 2
            val isAlt = rowIdx % 2 == 1
            val textStyle = if (isAlt) 3 else 2
            val centerStyle = if (isAlt) 5 else 4
            val savedDate = record.createdAt?.toDate()?.let { dateFormat.format(it) } ?: ""
            val sourceLabel = if (record.sourceType == BoreholeRecord.SOURCE_MANUAL) "يدوي" else "مسح ذكي"

            val values = listOf(
                (rowIdx + 1).toString(),
                record.wellName,
                record.ownerName,
                record.permitNumber,
                record.locationName,
                record.wellCoordinates,
                record.wellCoordSystem,
                record.landCoordinates,
                record.flowRate,
                record.area,
                record.depth,
                record.waterLevel,
                record.casingDiameter,
                record.pumpDetails,
                record.waterUse,
                record.aquiferType,
                record.drillingDate,
                record.status,
                record.extraDetails,
                sourceLabel,
                savedDate
            )

            append("""<row r="$excelRow" ht="26" customHeight="1">""")
            values.forEachIndexed { colIdx, cellVal ->
                val ref = "${columnLetter(colIdx)}$excelRow"
                if (colIdx == 0) {
                    append("""<c r="$ref" s="$centerStyle"><v>${rowIdx + 1}</v></c>""")
                } else {
                    val style = if (colIdx in setOf(6, 8, 9, 10, 11, 12, 16, 17, 19, 20)) {
                        centerStyle
                    } else {
                        textStyle
                    }
                    appendInlineStringCell(ref, styleIndex = style, value = cellVal)
                }
            }
            append("""</row>""")
        }
        append("""</sheetData>""")

        append("""<autoFilter ref="A1:$lastCol$lastRow"/>""")
        append("""<pageMargins left="0.4" right="0.4" top="0.5" bottom="0.5" header="0.3" footer="0.3"/>""")
        append("""</worksheet>""")
    }

    private fun StringBuilder.appendInlineStringCell(
        ref: String,
        styleIndex: Int,
        value: String
    ) {
        val safe = escapeXml(value)
        append("""<c r="$ref" s="$styleIndex" t="inlineStr"><is><t xml:space="preserve">$safe</t></is></c>""")
    }

    private fun columnLetter(zeroBasedIndex: Int): String {
        var idx = zeroBasedIndex
        val sb = StringBuilder()
        while (idx >= 0) {
            sb.insert(0, ('A' + (idx % 26)))
            idx = (idx / 26) - 1
        }
        return sb.toString()
    }

    private fun escapeXml(input: String): String {
        if (input.isEmpty()) return ""
        val sb = StringBuilder(input.length)
        for (ch in input) {
            // Strip illegal XML 1.0 control chars except tab, LF, CR
            val isValidXmlChar = ch == '\t' || ch == '\n' || ch == '\r' ||
                (ch.code in 0x20..0xD7FF) || (ch.code in 0xE000..0xFFFD)
            if (!isValidXmlChar) continue
            when (ch) {
                '&' -> sb.append("&amp;")
                '<' -> sb.append("&lt;")
                '>' -> sb.append("&gt;")
                '"' -> sb.append("&quot;")
                '\'' -> sb.append("&apos;")
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private const val CONTENT_TYPES_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
</Types>"""

    private const val ROOT_RELS_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""

    private const val WORKBOOK_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
    <sheet name="سجل المناقب" sheetId="1" r:id="rId1"/>
  </sheets>
</workbook>"""

    private const val WORKBOOK_RELS_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>"""

    // Style indices:
    // 0 = default
    // 1 = header (Deep Oasis Teal #0F5C6E fill, white bold text, centered, wrapped, border)
    // 2 = even body row (white, dark text, right-aligned RTL, wrapped, border)
    // 3 = odd body row (#F0F5F4 soft tint, dark text, right-aligned RTL, wrapped, border)
    // 4 = even body centered (for numeric/metric/date fields)
    // 5 = odd body centered
    private const val STYLES_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <fonts count="2">
    <font>
      <sz val="11"/>
      <color rgb="FF142124"/>
      <name val="Calibri"/>
    </font>
    <font>
      <b/>
      <sz val="11"/>
      <color rgb="FFFFFFFF"/>
      <name val="Calibri"/>
    </font>
  </fonts>
  <fills count="4">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="gray125"/></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FF0F5C6E"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFF0F5F4"/></patternFill></fill>
  </fills>
  <borders count="2">
    <border><left/><right/><top/><bottom/><diagonal/></border>
    <border>
      <left style="thin"><color rgb="FFC9D4D0"/></left>
      <right style="thin"><color rgb="FFC9D4D0"/></right>
      <top style="thin"><color rgb="FFC9D4D0"/></top>
      <bottom style="thin"><color rgb="FFC9D4D0"/></bottom>
      <diagonal/>
    </border>
  </borders>
  <cellStyleXfs count="1">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0"/>
  </cellStyleXfs>
  <cellXfs count="6">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
    <xf numFmtId="0" fontId="1" fillId="2" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1">
      <alignment horizontal="center" vertical="center" wrapText="1" readingOrder="2"/>
    </xf>
    <xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1">
      <alignment horizontal="right" vertical="center" wrapText="1" readingOrder="2"/>
    </xf>
    <xf numFmtId="0" fontId="0" fillId="3" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1">
      <alignment horizontal="right" vertical="center" wrapText="1" readingOrder="2"/>
    </xf>
    <xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1">
      <alignment horizontal="center" vertical="center" wrapText="1" readingOrder="2"/>
    </xf>
    <xf numFmtId="0" fontId="0" fillId="3" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1">
      <alignment horizontal="center" vertical="center" wrapText="1" readingOrder="2"/>
    </xf>
  </cellXfs>
</styleSheet>"""
}
