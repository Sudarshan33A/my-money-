package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
import com.example.data.DefaultCategories
import com.example.data.SaveResult
import com.example.data.TransactionDefaults
import com.example.data.TransactionEntity
import com.example.data.TransactionRepository
import com.example.data.TransactionSource
import com.example.data.TransactionStatus
import com.example.data.TransactionType
import com.example.data.TransactionUtils
import com.example.parser.PaymentParser
import com.example.parser.PaymentTestScenarios
import com.example.pdf.PdfReportGenerator
import com.example.ui.MainViewModel
import com.example.ui.TransactionFilter
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MyMoneyComprehensiveTest {

    @Test
    fun `all payment amounts with no minimum floor parse and format accurately`() {
        val cases = listOf(
            "0.01" to 1L,
            "0.50" to 50L,
            "1" to 100L,
            "10" to 1_000L,
            "20" to 2_000L,
            "50" to 5_000L,
            "100" to 10_000L,
            "500" to 50_000L,
            "₹5,000" to 500_000L,
            "Rs. 1,23,456.78" to 12_345_678L
        )
        cases.forEach { (input, expectedPaise) ->
            assertEquals("Failed for $input", expectedPaise, TransactionUtils.parseRupeesToPaise(input))
        }
        assertEquals("₹5,000", TransactionUtils.formatPaise(500_000L))
        assertEquals("₹10.50", TransactionUtils.formatPaise(1_050L))
        assertEquals("₹0.01", TransactionUtils.formatPaise(1L))
        assertNull(TransactionUtils.parseRupeesToPaise("0"))
        assertNull(TransactionUtils.parseRupeesToPaise("-10"))
    }

    @Test
    fun `all 10 test scenarios parse safely and keep IDs separate`() {
        assertEquals(10, PaymentTestScenarios.all.size)

        // Scenario 1: ₹10 small UPI payment
        val s1 = PaymentParser.parse(PaymentTestScenarios.all[0].rawMessage, TransactionSource.SMS)
        assertEquals(1_000L, s1.amountPaise)
        assertEquals("Ramesh Chai Stall", s1.recipientName)
        assertEquals(TransactionDefaults.NOT_AVAILABLE, s1.transactionId)
        assertEquals("435510002001", s1.upiReferenceNumber)
        assertEquals(TransactionType.DEBIT, s1.transactionType)
        assertEquals(TransactionStatus.COMPLETED, s1.status)

        // Scenario 2: ₹20 missing IDs
        val s2 = PaymentParser.parse(PaymentTestScenarios.all[1].rawMessage, TransactionSource.NOTIFICATION)
        assertEquals(2_000L, s2.amountPaise)
        assertEquals("Suresh Auto Driver", s2.recipientName)
        assertEquals(TransactionDefaults.NOT_AVAILABLE, s2.transactionId)
        assertNull(s2.upiReferenceNumber)

        // Scenario 3: ₹50 separate Txn ID and RRN
        val s3 = PaymentParser.parse(PaymentTestScenarios.all[2].rawMessage, TransactionSource.SMS)
        assertEquals(5_000L, s3.amountPaise)
        assertEquals("TXN20261220005088", s3.transactionId)
        assertEquals("435599887766", s3.upiReferenceNumber)
        assertNotEquals(s3.transactionId, s3.upiReferenceNumber)
        assertEquals("sharmabakery@ybl", s3.recipientUpiId)

        // Scenario 4: ₹100 long 42-char Txn ID
        val s4 = PaymentParser.parse(PaymentTestScenarios.all[3].rawMessage, TransactionSource.NOTIFICATION)
        assertEquals(10_000L, s4.amountPaise)
        assertEquals("T261220091530847291048572910485729104857AB", s4.transactionId)
        assertEquals(42, s4.transactionId.length)
        assertEquals("435511223344", s4.upiReferenceNumber)

        // Scenario 5: ₹500 full merchant details
        val s5 = PaymentParser.parse(PaymentTestScenarios.all[4].rawMessage, TransactionSource.SMS)
        assertEquals(50_000L, s5.amountPaise)
        assertEquals("dmart.express@icici", s5.recipientUpiId)
        assertEquals("9820123456", s5.recipientPhone)
        assertEquals("DM50020261220XYZ99", s5.transactionId)
        assertEquals("435544332211", s5.upiReferenceNumber)

        // Scenario 6: ₹5,000 bank transfer
        val s6 = PaymentParser.parse(PaymentTestScenarios.all[5].rawMessage, TransactionSource.SMS)
        assertEquals(500_000L, s6.amountPaise)
        assertEquals("IMPS2026122050000192", s6.transactionId)
        assertEquals("Bank Transfer", s6.paymentMethod)

        // Scenario 7: Ambiguous alert MUST NOT be COMPLETED
        val s7 = PaymentParser.parse(PaymentTestScenarios.all[6].rawMessage, TransactionSource.NOTIFICATION)
        assertEquals(75_000L, s7.amountPaise)
        assertEquals(TransactionType.UNKNOWN, s7.transactionType)
        assertEquals(TransactionStatus.NEEDS_REVIEW, s7.status)
        assertTrue(s7.isAmbiguous)

        // Scenario 8: Pending payment
        val s8 = PaymentParser.parse(PaymentTestScenarios.all[7].rawMessage, TransactionSource.NOTIFICATION)
        assertEquals(25_000L, s8.amountPaise)
        assertEquals(TransactionStatus.PENDING, s8.status)
        assertEquals("SWIGGYPEND998811", s8.transactionId)

        // Scenario 9: Failed payment
        val s9 = PaymentParser.parse(PaymentTestScenarios.all[8].rawMessage, TransactionSource.SMS)
        assertEquals(120_000L, s9.amountPaise)
        assertEquals(TransactionStatus.FAILED, s9.status)
        assertEquals("FLIPFAIL202612201200", s9.transactionId)

        // Scenario 10: Missing recipient & missing Txn ID fallback
        val s10 = PaymentParser.parse(PaymentTestScenarios.all[9].rawMessage, TransactionSource.SMS)
        assertEquals(35_000L, s10.amountPaise)
        assertEquals(TransactionDefaults.UNKNOWN_RECIPIENT, s10.recipientName)
        assertEquals(TransactionDefaults.NOT_AVAILABLE, s10.transactionId)
        assertEquals("435512349876", s10.upiReferenceNumber)
    }

    @Test
    fun `collect request is never auto-marked completed`() {
        val parsed = PaymentParser.parse(
            "Rahul has requested Rs 500 via UPI collect request. Approve to pay.",
            TransactionSource.NOTIFICATION
        )
        assertEquals(TransactionType.UNKNOWN, parsed.transactionType)
        assertEquals(TransactionStatus.NEEDS_REVIEW, parsed.status)
        assertTrue(parsed.isAmbiguous)
    }

    @Test
    fun `database persists all 10 scenarios across close and reopen with search and filters`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "test_persist_${System.currentTimeMillis()}.db"

        // Session 1: Insert all 10 scenarios
        val db1 = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .allowMainThreadQueries()
            .build()
        val repo1 = TransactionRepository(db1.transactionDao(), db1.categoryDao())
        repo1.ensureCategoriesSeeded()

        val baseTime = 1_766_200_000_000L
        PaymentTestScenarios.all.forEachIndexed { idx, scenario ->
            val parsed = PaymentParser.parse(scenario.rawMessage, scenario.source, baseTime + idx * 60_000L)
            val draft = parsed.toDraftEntity()!!
            val res = repo1.saveTransaction(draft)
            assertTrue("Scenario ${scenario.number} should save cleanly", res is SaveResult.Success)
        }

        // Duplicate attempt for Scenario 3 should be detected
        val dupDraft = PaymentParser.parse(PaymentTestScenarios.all[2].rawMessage, TransactionSource.SMS).toDraftEntity()!!
        val dupRes = repo1.saveTransaction(dupDraft, allowDuplicate = false)
        assertTrue(dupRes is SaveResult.DuplicateDetected)
        db1.close()

        // Session 2: Reopen DB to simulate app restart
        val db2 = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .allowMainThreadQueries()
            .build()
        val repo2 = TransactionRepository(db2.transactionDao(), db2.categoryDao())
        val saved = repo2.getAllTransactions()
        assertEquals(10, saved.size)

        // Search tests
        assertEquals(1, MainViewModel.filterTransactions(saved, DefaultCategories.list, "sharmabakery@ybl", TransactionFilter.ALL).size)
        assertEquals(1, MainViewModel.filterTransactions(saved, DefaultCategories.list, "T261220091530847291048572910485729104857AB", TransactionFilter.ALL).size)
        assertEquals(1, MainViewModel.filterTransactions(saved, DefaultCategories.list, "435512349876", TransactionFilter.ALL).size)
        assertEquals(1, MainViewModel.filterTransactions(saved, DefaultCategories.list, "5000", TransactionFilter.ALL).size)
        assertEquals(1, MainViewModel.filterTransactions(saved, DefaultCategories.list, "Morning tea", TransactionFilter.ALL).size)

        // Missing-data filters
        val missingRecipient = MainViewModel.filterTransactions(saved, DefaultCategories.list, "", TransactionFilter.MISSING_RECIPIENT)
        assertTrue(missingRecipient.isNotEmpty())
        assertTrue(missingRecipient.all { it.recipientName == TransactionDefaults.UNKNOWN_RECIPIENT })

        val missingTxnId = MainViewModel.filterTransactions(saved, DefaultCategories.list, "", TransactionFilter.MISSING_TXN_ID)
        assertTrue(missingTxnId.size >= 3)
        assertTrue(missingTxnId.all { it.transactionId == TransactionDefaults.NOT_AVAILABLE })

        val needsReview = MainViewModel.filterTransactions(saved, DefaultCategories.list, "", TransactionFilter.NEEDS_REVIEW)
        assertEquals(1, needsReview.size)

        db2.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun `migration 1 to 2 preserves legacy rows without inventing missing IDs`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "test_migration_${System.currentTimeMillis()}.db"

        // Create legacy v1 schema directly via SQLiteOpenHelper
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE transactions (
                                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                amount REAL NOT NULL,
                                title TEXT NOT NULL,
                                category TEXT NOT NULL,
                                note TEXT,
                                timestamp INTEGER NOT NULL,
                                type TEXT NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            "INSERT INTO transactions (amount, title, category, note, timestamp, type) VALUES (10.0, 'Tea Stall', 'Food', 'Chai', 1700000000000, 'DEBIT')"
                        )
                        db.execSQL(
                            "INSERT INTO transactions (amount, title, category, note, timestamp, type) VALUES (250.5, '', 'Other', NULL, 1700000060000, 'MAYBE')"
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        helper.writableDatabase.close()
        helper.close()

        // Reopen with Room v2 and MIGRATION_1_2
        val migratedDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(AppDatabase.MIGRATION_1_2)
            .allowMainThreadQueries()
            .build()

        val rows = migratedDb.transactionDao().getAll()
        assertEquals(2, rows.size)

        val tea = rows.first { it.amountPaise == 1_000L }
        assertEquals("Tea Stall", tea.recipientName)
        assertEquals(TransactionDefaults.NOT_AVAILABLE, tea.transactionId)
        assertNull(tea.upiReferenceNumber)
        assertEquals(TransactionStatus.COMPLETED.name, tea.status)
        assertEquals(TransactionSource.IMPORTED.name, tea.source)

        val blank = rows.first { it.amountPaise == 25_050L }
        assertEquals(TransactionDefaults.UNKNOWN_RECIPIENT, blank.recipientName)
        assertEquals(TransactionDefaults.NOT_AVAILABLE, blank.transactionId)
        assertEquals(TransactionStatus.NEEDS_REVIEW.name, blank.status)
        assertEquals(TransactionType.UNKNOWN.name, blank.transactionType)

        migratedDb.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun `pdf report planner creates multiple pages with non-truncated long transaction IDs`() {
        val now = System.currentTimeMillis()
        val longTxnId = "T20261220LONGIDABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789EXTRASEGMEN9999END"
        val sampleList = (1..18).map { i ->
            TransactionEntity(
                id = i.toLong(),
                amountPaise = i * 5_000L,
                recipientName = "Merchant #$i Payments Pvt Ltd",
                recipientUpiId = "merchant$i@okhdfcbank",
                recipientPhone = "98200000${String.format("%02d", i)}",
                merchantName = "Merchant Store $i",
                transactionId = "${longTxnId}_$i",
                upiReferenceNumber = "4355123456${String.format("%02d", i)}",
                paymentMethod = "UPI",
                categoryId = "shopping",
                note = "Multi-page PDF verification item #$i with full untruncated identifier",
                transactionDateTime = now - i * 3600_000L,
                transactionType = TransactionType.DEBIT.name,
                status = if (i % 5 == 0) TransactionStatus.NEEDS_REVIEW.name else TransactionStatus.COMPLETED.name,
                source = TransactionSource.SMS.name,
                fingerprint = "fp_$i",
                createdAt = now,
                updatedAt = now
            )
        }

        val pages = PdfReportGenerator.planPages(sampleList)
        assertTrue("18 detailed rows should span multiple pages (got ${pages.size})", pages.size >= 2)

        val flattened = pages.flatten()
        assertEquals(18, flattened.size)

        // Verify ZERO characters of any long transaction ID are lost across wrapped lines
        flattened.forEachIndexed { idx, block ->
            val joinedTxnLine = block.txnIdLines.joinToString("")
            val expected = "Transaction ID: ${longTxnId}_${idx + 1}"
            assertEquals("Transaction ID must not truncate or drop characters", expected, joinedTxnLine)
            assertTrue("Long ID should wrap cleanly across >= 2 lines", block.txnIdLines.size >= 2)
        }
    }
}
