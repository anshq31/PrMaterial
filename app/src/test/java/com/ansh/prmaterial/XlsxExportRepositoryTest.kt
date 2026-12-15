package com.ansh.prmaterial

import com.ansh.prmaterial.data.export.XlsxExportRepository
import com.ansh.prmaterial.domain.model.InventoryItem
import com.ansh.prmaterial.domain.model.InventoryRequest
import com.ansh.prmaterial.domain.model.RequestStatus
import com.ansh.prmaterial.domain.model.UnitOfMeasure
import java.io.ByteArrayInputStream
import java.time.Instant
import java.util.zip.ZipInputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Test

class XlsxExportRepositoryTest {
    @Test
    fun createsConsolidatedWorkbookWithAttributionAndNoDrafts() = runBlocking {
        val submitted = request("r-1", RequestStatus.SUBMITTED, "Ada Member", "Steel <bracket>", 3.5)
        val draft = request("r-2", RequestStatus.DRAFT, "Draft Member", "Unsubmitted item", 9.0)

        val entries = unzip(XlsxExportRepository().exportRequests("North Plant", "2026-11-07", listOf(submitted, draft)))
        val sheet = entries.getValue("xl/worksheets/sheet1.xml")

        assertTrue(entries.containsKey("xl/workbook.xml"))
        assertTrue(sheet.contains("North Plant"))
        assertTrue(sheet.contains("2026-11-07"))
        assertTrue(sheet.contains("Steel &lt;bracket&gt;"))
        assertTrue(sheet.contains("Ada Member"))
        assertTrue(sheet.contains("<pane ySplit=\"4\" topLeftCell=\"A5\""))
        assertTrue(sheet.contains("S.No"))
        assertFalse(sheet.contains("Unsubmitted item"))
        assertFalse(sheet.contains("Draft Member"))
    }

    @Test
    fun removesXmlForbiddenControlCharactersFromCellText() = runBlocking {
        val request = request("r-control", RequestStatus.SUBMITTED, "Ada\u0001Member", "Steel\u000B<bracket>", 3.5)
        val entries = unzip(XlsxExportRepository().exportRequests("North Plant", "2026-11-07", listOf(request)))
        val sheet = entries.getValue("xl/worksheets/sheet1.xml")

        assertFalse(sheet.contains('\u0001'))
        assertFalse(sheet.contains('\u000B'))
        assertTrue(sheet.contains("Steel&lt;bracket&gt;"))
        DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(ByteArrayInputStream(sheet.toByteArray()))
        Unit
    }

    private fun request(id: String, status: RequestStatus, requester: String, description: String, quantity: Double) =
        InventoryRequest(
            requestId = id,
            groupId = "group-1",
            title = null,
            createdBy = "user-$id",
            createdByName = requester,
            createdAt = Instant.parse("2026-11-01T10:00:00Z"),
            updatedAt = Instant.parse("2026-11-02T10:00:00Z"),
            status = status,
            items = listOf(InventoryItem("item-$id", 1, "2026-11-08", description, uom = UnitOfMeasure.KG, quantity = quantity))
        )

    private fun unzip(bytes: ByteArray): Map<String, String> = buildMap {
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                put(entry.name, zip.readBytes().decodeToString())
                zip.closeEntry()
            }
        }
    }
}
