package com.example.parser

import com.example.data.TransactionSource

data class PaymentTestScenario(
    val number: Int,
    val title: String,
    val summary: String,
    val rawMessage: String,
    val source: TransactionSource,
    val expectedNote: String? = null
)

/**
 * Built-in library of 10 realistic test scenarios covering every payment amount (no minimum floor),
 * separate Transaction ID vs RRN, long Transaction IDs, missing fields, ambiguous notifications,
 * pending/failed states, and collect requests.
 */
object PaymentTestScenarios {
    val all: List<PaymentTestScenario> = listOf(
        PaymentTestScenario(
            number = 1,
            title = "₹10 Small UPI Payment",
            summary = "Verifies no minimum amount floor (₹10 Chai Stall).",
            rawMessage = "Rs.10.00 debited from A/C XX4821 and paid to Ramesh Chai Stall via UPI on 20-Dec-26. UPI Ref: 435510002001. Note: Morning tea",
            source = TransactionSource.SMS,
            expectedNote = "Morning tea"
        ),
        PaymentTestScenario(
            number = 2,
            title = "₹20 Auto Payment (No IDs)",
            summary = "Missing Txn ID stays \"Not Available\", RRN stays null.",
            rawMessage = "Paid ₹20 to Suresh Auto Driver via UPI for station drop.",
            source = TransactionSource.NOTIFICATION,
            expectedNote = "station drop"
        ),
        PaymentTestScenario(
            number = 3,
            title = "₹50 Separate Txn ID & RRN",
            summary = "Verifies Transaction ID and UPI Reference (RRN) stay separate.",
            rawMessage = "INR 50.00 debited from HDFC A/c XX9912 paid to Sharma Bakery (sharmabakery@ybl). Txn ID: TXN20261220005088. UPI Ref No: 435599887766.",
            source = TransactionSource.SMS
        ),
        PaymentTestScenario(
            number = 4,
            title = "₹100 Long 42-Char Txn ID",
            summary = "Verifies non-truncated wrapping in PDF & Copy Txn ID button.",
            rawMessage = "₹100 debited via UPI paid to Metro Transit Card. Transaction ID: T261220091530847291048572910485729104857AB. RRN: 435511223344. Note: Metro top-up",
            source = TransactionSource.NOTIFICATION
        ),
        PaymentTestScenario(
            number = 5,
            title = "₹500 Full Merchant Details",
            summary = "Captures UPI ID, phone, merchant name, Txn ID, RRN & category.",
            rawMessage = "Rs 500.00 paid to DMart Express at DMart Express (dmart.express@icici) Mob: 9820123456. Txn ID: DM50020261220XYZ99. UPI Ref: 435544332211. Note: Weekly groceries",
            source = TransactionSource.SMS
        ),
        PaymentTestScenario(
            number = 6,
            title = "₹5,000 Bank Transfer (NEFT/IMPS)",
            summary = "High-value transfer with separate UTR/Txn ID and note.",
            rawMessage = "INR 5,000.00 debited from A/C XX3019 transferred to Anita Deshmukh via IMPS. Transaction ID: IMPS2026122050000192. Note: House maintenance",
            source = TransactionSource.SMS
        ),
        PaymentTestScenario(
            number = 7,
            title = "Ambiguous Alert → Needs Review",
            summary = "Never auto-marks ambiguous notification as COMPLETED.",
            rawMessage = "UPI Alert: ₹750 transaction update on account XX4821. Tap to check status.",
            source = TransactionSource.NOTIFICATION
        ),
        PaymentTestScenario(
            number = 8,
            title = "Pending Payment Alert",
            summary = "Detected as PENDING (not COMPLETED) with Txn ID preserved.",
            rawMessage = "Your payment of Rs. 250.00 to Swiggy Foods is pending processing. Txn ID: SWIGGYPEND998811. UPI Ref: 435577665544.",
            source = TransactionSource.NOTIFICATION
        ),
        PaymentTestScenario(
            number = 9,
            title = "Failed Payment Alert",
            summary = "Detected as FAILED with ₹1,200 & separate IDs preserved.",
            rawMessage = "Transaction of ₹1,200.00 to Flipkart Online failed due to bank timeout. Transaction ID: FLIPFAIL202612201200. RRN: 435566778899.",
            source = TransactionSource.SMS
        ),
        PaymentTestScenario(
            number = 10,
            title = "Missing Recipient Debit",
            summary = "Falls back to \"Unknown Recipient\" & \"Not Available\" without inventing data.",
            rawMessage = "Rs 350.00 debited from A/c XX4821 on 20-Dec-26. UPI Ref: 435512349876.",
            source = TransactionSource.SMS
        )
    )
}
