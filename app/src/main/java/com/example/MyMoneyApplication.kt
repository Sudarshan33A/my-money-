package com.example

import android.app.Application
import com.example.data.AppDatabase
import com.example.data.TransactionRepository

class MyMoneyApplication : Application() {
    val database: AppDatabase by lazy { AppDatabase.getInstance(this) }
    val repository: TransactionRepository by lazy {
        TransactionRepository(
            transactionDao = database.transactionDao(),
            categoryDao = database.categoryDao()
        )
    }
}
