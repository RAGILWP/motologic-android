package com.motologic.serviceflow.fake

import com.motologic.serviceflow.data.model.TransactionHistoryDto
import com.motologic.serviceflow.data.repository.HistoryRepository

class FakeHistoryRepository : HistoryRepository {

    var transactionsByWorkshop: MutableMap<String, List<TransactionHistoryDto>> = mutableMapOf()
    var loadError: Throwable? = null
    var loadCallCount: Int = 0
        private set

    override suspend fun getCompletedTransactions(
        workshopId: String,
        limit: Long,
    ): List<TransactionHistoryDto> {
        loadCallCount++
        loadError?.let { throw it }
        return (transactionsByWorkshop[workshopId] ?: emptyList())
            .take(limit.toInt())
            .toList()
    }
}
