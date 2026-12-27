package com.example.data

import kotlinx.coroutines.flow.Flow

class CommandHistoryRepository(private val dao: CommandLogDao) {
    val logs: Flow<List<CommandLogEntity>> = dao.observeAll()

    suspend fun record(entry: CommandLogEntity): Long = dao.insert(entry)

    suspend fun deleteById(id: Long) = dao.deleteById(id)

    suspend fun clearAll() = dao.clearAll()
}
