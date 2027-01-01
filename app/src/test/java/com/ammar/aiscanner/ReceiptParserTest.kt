package com.ammar.aiscanner

import com.ammar.aiscanner.ai.LayoutRows.Line as L
import com.ammar.aiscanner.ai.ReceiptParser
import com.ammar.aiscanner.data.ExpenseExport
import com.ammar.aiscanner.data.ScanDocument
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.ZipFile

class ReceiptParserTest {

    @Test
    fun supermarketReceipt() {
        val text = """
            AL-FATAH STORE
            Main Boulevard, Lahore
            Tel: 042-1234567
            Date: 14/12/2026  18:32
            Milk 1L            320.00
            Bread              150.00
            Subtotal           470.00
            GST 17%             79.90
            TOTAL Rs.         1,549.90
            Thank you
        """.trimIndent()
        val r = ReceiptParser.parse(text)
        assertEquals("AL-FATAH STORE", r.merchant)
        assertEquals("2026-12-14", r.date)
        assertEquals("1549.90", r.total)
        assertEquals("79.90", r.tax)
        assertEquals("PKR", r.currency)
    }

    @Test
    fun usInvoiceMonthFirstDate() {
        val text = """
            Invoice #2231
            Blue Bottle Coffee
            Dec 3, 2026
            Latte  $5.50
            Sales Tax  $0.48
            Amount Due
            $5.98
        """.trimIndent()
        val r = ReceiptParser.parse(text)
        assertEquals("Blue Bottle Coffee", r.merchant)
        assertEquals("2026-12-03", r.date)
        assertEquals("5.98", r.total)
        assertEquals("0.48", r.tax)
        assertEquals("USD", r.currency)
    }

    @Test
    fun ocrSpacesInsideAmountsAreRepaired() {
        // Exact OCR output from the emulator for a cafe receipt.
        val text = "CHAI POINT CAFE\nDate: 09/12/2026  16:05\nSubtotal  2,100. 00\nGST 5%  105.00\nTOTAL Rs.  2, 205.00\nPaid: Card * ***4821"
        val r = ReceiptParser.parse(text)
        assertEquals("2205.00", r.total)
        assertEquals("105.00", r.tax)
        assertEquals("Subtotal  2,100.00\nTOTAL Rs.  2,205.00", ReceiptParser.cleanNumbers("Subtotal  2,100. 00\nTOTAL Rs.  2, 205.00"))
    }

    @Test
    fun ratiosAreNotDates() {
        val d = com.ammar.aiscanner.ai.SmartClassifier.dates("Train / validation / test split 70/15/15\nMeeting 11/12/2026")
        assertEquals(listOf("11/12/2026"), d)
    }

    @Test
    fun usNumericDateIsDetected() {
        assertEquals("2026-12-25", ReceiptParser.parse("Shop\n12/25/2026\nTotal 10.00").date)
    }

    @Test
    fun xlsxAndCsvAreWritten() {
        val docs = listOf(
            ScanDocument(id = "1", title = "Store, \"A\"", merchant = "Store A", receiptDate = "2026-12-01", total = "10.50", tax = "1.00", currency = "USD"),
            ScanDocument(id = "2", title = "B", merchant = "B & Co <x>", receiptDate = "2026-12-02", total = "4.50", tax = "", currency = "USD")
        )
        val dir = createTempDir()
        val xlsx = ExpenseExport.xlsx(docs, File(dir, "e.xlsx"), "December 2026")
        ZipFile(xlsx).use { z ->
            val sheet = z.getInputStream(z.getEntry("xl/worksheets/sheet1.xml")).readBytes().decodeToString()
            assertTrue(sheet.contains("B &amp; Co &lt;x&gt;"))
            assertTrue(sheet.contains("<f>SUM(D2:D3)</f>"))
            assertTrue(sheet.contains("<v>10.5</v>"))
        }
        val csv = ExpenseExport.csv(docs, File(dir, "e.csv")).readText()
        assertTrue(csv.contains("\"Store, \"\"A\"\"\""))
        assertTrue(csv.contains(",TOTAL,,15.00,1.00"))
        dir.deleteRecursively()
    }
}

class LayoutRowsTest {
    @Test
    fun columnBlocksBecomeRows() {
        // ML Kit order: label column, then amount column (as seen on the emulator).
        val lines = listOf(
            L("AL-FATAH STORE", 60, 80, 500, 130),
            L("Milk 1L", 60, 480, 250, 520),
            L("GST 17%", 60, 880, 250, 920),
            L("TOTAL Rs.", 60, 1120, 330, 1172),
            L("320.00", 500, 482, 640, 522),
            L("79.90", 520, 878, 640, 918),
            L("1,549.90", 560, 1118, 800, 1170)
        )
        val rows = com.ammar.aiscanner.ai.LayoutRows.join(lines)
        assertEquals("AL-FATAH STORE\nMilk 1L  320.00\nGST 17%  79.90\nTOTAL Rs.  1,549.90", rows)
        val r = ReceiptParser.parse(rows)
        assertEquals("1549.90", r.total)
        assertEquals("79.90", r.tax)
    }
}
