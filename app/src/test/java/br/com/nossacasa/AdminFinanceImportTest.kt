package br.com.nossacasa

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import java.util.zip.ZipEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AdminFinanceImportTest {
    @Test
    fun parsesGooglePlayEarningsAndFiltersOtherPackages() {
        val csv = """Transaction Date,Transaction Type,Description,Product Title,SKU ID,Package ID,Merchant Currency,Amount (Merchant Currency)
"Dec 1, 2026",Charge,GPA.111,Plano mensal,sub_monthly,br.com.nossacasa,BRL,100.00
"Dec 1, 2026",Google fee,GPA.111,Plano mensal,sub_monthly,br.com.nossacasa,BRL,-15.00
"Dec 1, 2026",Tax,GPA.111,Plano mensal,sub_monthly,br.com.nossacasa,BRL,-5.00
"Dec 2, 2026",Charge refund,GPA.111,Plano mensal,sub_monthly,br.com.nossacasa,BRL,-100.00
"Dec 2, 2026",Google fee refund,GPA.111,Plano mensal,sub_monthly,br.com.nossacasa,BRL,15.00
"Dec 2, 2026",Tax refund,GPA.111,Plano mensal,sub_monthly,br.com.nossacasa,BRL,5.00
"Dec 2, 2026",Charge,GPA.222,Outro app,other,com.example.other,BRL,999.00
"""
        val rows = parsePlayEarnings(csv.toByteArray(Charsets.UTF_8))

        assertEquals(6, rows.size)
        assertEquals("2026-12-01", rows.first().date)
        assertEquals("BRL", rows.first().currency)
        assertEquals(10_000L, rows.first().gross)
        assertEquals(1_500L, rows[1].fee)
        assertEquals(500L, rows[2].tax)
        assertEquals(10_000L, rows[3].refund)
        assertEquals(-1_500L, rows[4].fee)
        assertEquals(-500L, rows[5].tax)
        assertEquals(0L, rows.sumOf { it.net })
    }

    @Test
    fun readsUtf16GooglePlayCsv() {
        val csv = "Transaction Type,Amount (Merchant Currency),Merchant Currency,Package ID\nCharge,10.00,BRL,br.com.nossacasa\n"
        val rows = parsePlayEarnings(csv.toByteArray(Charsets.UTF_16))
        assertEquals(1, rows.size)
        assertEquals(1_000L, rows.single().gross)
    }

    @Test
    fun importsCsvInsideGooglePlayZip() {
        val csv = "Transaction Type,Amount (Merchant Currency),Merchant Currency,Package ID\nCharge,10.00,BRL,br.com.nossacasa\n"
        val zipped = ByteArrayOutputStream()
        ZipOutputStream(zipped).use { zip ->
            zip.putNextEntry(ZipEntry("earnings.csv"))
            zip.write(csv.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }

        val rows = parsePlayEarnings(zipped.toByteArray())
        assertEquals(1, rows.size)
        assertEquals(1_000L, rows.single().gross)
    }

    @Test
    fun createsRealXlsxPackageWithWorksheet() {
        val output = ByteArrayOutputStream()
        writeXlsx(output, "Teste", listOf("Campo", "Valor"), listOf(listOf("Receita", "100,00")))

        val entries = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(output.toByteArray())).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                entries[entry.name] = zip.readBytes().toString(Charsets.UTF_8)
            }
        }

        assertTrue(entries.containsKey("[Content_Types].xml"))
        assertTrue(entries.containsKey("xl/workbook.xml"))
        assertTrue(entries.containsKey("xl/worksheets/sheet1.xml"))
        assertTrue(entries["xl/worksheets/sheet1.xml"].orEmpty().contains("Receita"))
        assertTrue(entries["xl/worksheets/sheet1.xml"].orEmpty().contains("100,00"))
    }
}
