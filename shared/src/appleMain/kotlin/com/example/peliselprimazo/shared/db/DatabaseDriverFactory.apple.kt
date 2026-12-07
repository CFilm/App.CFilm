package com.example.peliselprimazo.shared.db

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.native.NativeSqliteDriver

actual class DatabaseDriverFactory {
    actual fun createDriver(): SqlDriver {
        return NativeSqliteDriver(PelisDatabase.Schema, "pelis_el_primazo_db.db")
    }
}
