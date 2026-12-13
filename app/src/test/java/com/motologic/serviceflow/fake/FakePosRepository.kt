package com.motologic.serviceflow.fake

import com.motologic.serviceflow.data.model.TransactionReceiptDto
import com.motologic.serviceflow.data.repository.PosCheckoutItemPayload
import com.motologic.serviceflow.data.repository.PosRepository

data class RecordedCheckoutCall(
    val nopol: String,
    val whatsapp: String?,
    val items: List<PosCheckoutItemPayload>,
    val idempotencyKey: String,
    val paymentMethodDbValue: String,
)

data class RecordedWorkOrderLink(
    val workOrderId: String,
    val workshopId: String,
    val transactionId: String,
)

class FakePosRepository : PosRepository {

    val checkoutCalls = mutableListOf<RecordedCheckoutCall>()
    val workOrderLinks = mutableListOf<RecordedWorkOrderLink>()

    var nextTransactionId: String = "tx-12345678-aaaa-bbbb-cccc-1234567890ab"
    var receiptResult: TransactionReceiptDto? = null
    var checkoutError: Throwable? = null
    var linkError: Throwable? = null

    override suspend fun completeTransaction(
        nopol: String,
        whatsapp: String?,
        items: List<PosCheckoutItemPayload>,
        idempotencyKey: String,
        paymentMethodDbValue: String,
    ): String {
        checkoutCalls.add(
            RecordedCheckoutCall(
                nopol = nopol,
                whatsapp = whatsapp,
                items = items.toList(),
                idempotencyKey = idempotencyKey,
                paymentMethodDbValue = paymentMethodDbValue,
            )
        )
        checkoutError?.let { throw it }
        return nextTransactionId
    }

    override suspend fun getTransactionReceipt(
        transactionId: String,
        workshopId: String,
    ): TransactionReceiptDto? = receiptResult

    override suspend fun linkTransactionToWorkOrder(
        workOrderId: String,
        workshopId: String,
        transactionId: String,
    ) {
        linkError?.let { throw it }
        workOrderLinks.add(
            RecordedWorkOrderLink(
                workOrderId = workOrderId,
                workshopId = workshopId,
                transactionId = transactionId,
            )
        )
    }
}
