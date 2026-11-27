package ke.co.velvetbingwahub.companion

import org.junit.Assert.*
import org.junit.Test

class PaymentSmsParserTest {
    @Test fun parsesReceivedConfirmation() {
        val parsed = PaymentSmsParser.parse(
            "QAB12CD34E Confirmed. You have received Ksh55.00 from 0712345678."
        )
        assertNotNull(parsed)
        assertEquals("QAB12CD34E", parsed!!.receipt)
        assertEquals(55, parsed.amountKes)
        assertEquals("254712345678", parsed.payerPhone)
    }

    @Test fun parsesActualSafaricomTillMessageFormat() {
        val parsed = PaymentSmsParser.parse(
            "AB12CD34EF Confirmed.on 26/11/26 at 11:56 PMKSH13.00 received from 254700000000. New Account balance is KSH1,929.55. Transaction cost, KSH0.00. Receiving payments of Ksh 500 & below in your Lipa na M-PESA till is now FREE!"
        )
        assertNotNull(parsed)
        assertEquals("AB12CD34EF", parsed!!.receipt)
        assertEquals(13, parsed.amountKes)
        assertEquals("254700000000", parsed.payerPhone)
    }

    @Test fun rejectsSentPayment() {
        assertNull(PaymentSmsParser.parse("QAB12CD34E Confirmed. Ksh55.00 sent to 0712345678."))
    }

    @Test fun rejectsMessageWithoutReceiptOrPhone() {
        assertNull(PaymentSmsParser.parse("QAB12CD34E Confirmed. You have received Ksh55.00 from a customer"))
    }

    @Test fun rejectsNonWholeShillingAmount() {
        assertNull(PaymentSmsParser.parse("QAB12CD34E Confirmed. KSH13.50 received from 254769725899"))
    }
}
